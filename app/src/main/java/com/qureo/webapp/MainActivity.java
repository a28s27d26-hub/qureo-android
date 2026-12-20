package com.qureo.webapp;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Base64;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Toast;

/** The app shell: a full screen WebView that behaves like a native app around the Qureo site. */
public class MainActivity extends Activity {

    private static final String SITE_HOST = "qureo-portal.vercel.app";
    private static final int REQ_FILE = 1201;
    private static final int REQ_STORAGE = 1202;

    private WebView web;
    private View offlineView;
    private ProgressBar progress;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private ValueCallback<Uri[]> fileCallback;
    private boolean offlineShown;

    private Handler pushTick;

    private String pendingUrl;
    private String pendingUserAgent;
    private String pendingDisposition;
    private String pendingMime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        web = findViewById(R.id.web);
        offlineView = findViewById(R.id.offline);
        progress = findViewById(R.id.progress);
        connectivity = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        configureWeb();

        Button retry = findViewById(R.id.retry);
        retry.setOnClickListener(v -> {
            if (isOnline()) {
                hideOffline();
                loadStartUrl();
            } else {
                showOffline();
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
            hideOffline();
        } else if (isOnline()) {
            loadStartUrl();
        } else {
            showOffline();
        }

        watchNetwork();
        fetchPushToken();
        askForNotificationPermission();
        // The site signs in without a page reload, so keep re-sending the token:
        // it can only be stored once the session exists.
        pushTick = new Handler(Looper.getMainLooper());
        pushTick.postDelayed(new Runnable() {
            @Override
            public void run() {
                fetchPushToken();
                if (pushTick != null) {
                    pushTick.postDelayed(this, 45000);
                }
            }
        }, 45000);
    }

    /** Keeps the FCM token fresh and hands it to the API so the site can reach this device. */
    private void fetchPushToken() {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                    .addOnSuccessListener(token -> {
                        android.util.Log.i(PushTokens.TAG, "token " + token);
                        PushTokens.register(this, token);
                    })
                    .addOnFailureListener(e ->
                            android.util.Log.i(PushTokens.TAG, "token failed: " + e));
        } catch (Throwable t) {
            android.util.Log.i(PushTokens.TAG, "firebase unavailable: " + t);
        }
    }

    private void askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1401);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWeb() {
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setTextZoom(100);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.setBackgroundColor(0xFF0A0B10);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        web.addJavascriptInterface(new Bridge(), "QureoNative");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUri(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUri(Uri.parse(url));
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progress.setVisibility(View.GONE);
                if (isOnline()) {
                    hideOffline();
                }
                // The token has to be re-sent once the user is signed in, because the
                // first attempt runs before there is a session to attach it to.
                fetchPushToken();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    showOffline();
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                recreate();
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE);
                    return true;
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                startDownload(url, userAgent, contentDisposition, mimeType));

        web.setOnLongClickListener(v -> {
            WebView.HitTestResult result = web.getHitTestResult();
            if (result == null) {
                return false;
            }
            int type = result.getType();
            if (type == WebView.HitTestResult.IMAGE_TYPE) {
                String imageUrl = result.getExtra();
                if (imageUrl != null) {
                    showImageMenu(imageUrl);
                    return true;
                }
            } else if (type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                final String fallback = result.getExtra();
                Handler handler = new Handler(Looper.getMainLooper()) {
                    @Override
                    public void handleMessage(Message msg) {
                        String src = msg.getData() == null ? null : msg.getData().getString("src");
                        showImageMenu(src != null ? src : fallback);
                    }
                };
                web.requestFocusNodeHref(Message.obtain(handler));
                return true;
            }
            return false;
        });
    }

    private void loadStartUrl() {
        String url = BuildConfig.START_URL;
        Intent intent = getIntent();
        if (intent != null) {
            String extra = intent.getStringExtra("open_url");
            if (extra != null && extra.startsWith("https://" + SITE_HOST)) {
                url = extra;
                intent.removeExtra("open_url");
            }
        }
        web.loadUrl(url);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getStringExtra("open_url") != null) {
            loadStartUrl();
        }
    }

    private boolean handleUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();

        if (scheme.equals("http") || scheme.equals("https")) {
            if (host.equals(SITE_HOST) || host.endsWith("." + SITE_HOST)) {
                return false;
            }
            openExternally(uri);
            return true;
        }
        if (scheme.equals("tel") || scheme.equals("mailto") || scheme.equals("sms")
                || scheme.equals("whatsapp") || scheme.equals("geo") || scheme.equals("intent")
                || scheme.equals("market") || scheme.equals("tg") || scheme.equals("upi")) {
            openExternally(uri);
            return true;
        }
        return false;
    }

    private void openExternally(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            toast(getString(R.string.no_app_for_link));
        }
    }

    private void showImageMenu(final String imageUrl) {
        String[] actions = {
                getString(R.string.image_open),
                getString(R.string.image_save),
                getString(R.string.image_copy)
        };
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(R.string.image_menu_title)
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        Intent intent = new Intent(MainActivity.this, ImageViewerActivity.class);
                        intent.putExtra(ImageViewerActivity.EXTRA_URL, imageUrl);
                        startActivity(intent);
                    } else if (which == 1) {
                        startDownload(imageUrl, web.getSettings().getUserAgentString(), null, guessMime(imageUrl));
                    } else {
                        ClipboardManager clipboard =
                                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(ClipData.newPlainText("image", imageUrl));
                            toast(getString(R.string.copied));
                        }
                    }
                })
                .show();
    }

    private static String guessMime(String url) {
        String lower = url.toLowerCase();
        if (lower.contains(".png")) return "image/png";
        if (lower.contains(".webp")) return "image/webp";
        if (lower.contains(".gif")) return "image/gif";
        if (lower.contains(".pdf")) return "application/pdf";
        return "image/jpeg";
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (url == null) {
            return;
        }
        if (url.startsWith("blob:")) {
            saveBlob(url, mimeType);
            return;
        }
        if (url.startsWith("data:")) {
            saveDataUrl(mimeType, url);
            return;
        }
        if (Downloads.needsStoragePermission(this)) {
            pendingUrl = url;
            pendingUserAgent = userAgent;
            pendingDisposition = contentDisposition;
            pendingMime = mimeType;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        Downloads.enqueue(this, url, userAgent, contentDisposition, mimeType);
        toast(getString(R.string.downloading));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
                && pendingUrl != null) {
            Downloads.enqueue(this, pendingUrl, pendingUserAgent, pendingDisposition, pendingMime);
            pendingUrl = null;
        }
    }

    private void saveBlob(String url, String mimeType) {
        String script = "(function(){var u=" + jsString(url) + ";var m=" + jsString(mimeType == null ? "" : mimeType) + ";"
                + "var x=new XMLHttpRequest();x.open('GET',u);x.responseType='blob';"
                + "x.onload=function(){var b=x.response;var f=new FileReader();"
                + "f.onloadend=function(){QureoNative.saveDataUrl(b.type||m,f.result);};"
                + "f.readAsDataURL(b);};x.onerror=function(){QureoNative.failed();};x.send();})();";
        web.evaluateJavascript(script, null);
    }

    private static String jsString(String value) {
        return "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    private void saveDataUrl(String mimeType, String dataUrl) {
        if (dataUrl == null) {
            return;
        }
        int comma = dataUrl.indexOf(',');
        if (comma < 0) {
            toast(getString(R.string.download_failed));
            return;
        }
        String header = dataUrl.substring(0, comma);
        String type = mimeType;
        if ((type == null || type.isEmpty()) && header.contains(":")) {
            int semi = header.indexOf(';');
            type = header.substring(header.indexOf(':') + 1, semi < 0 ? header.length() : semi);
        }
        byte[] bytes;
        try {
            bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
        } catch (Exception e) {
            toast(getString(R.string.download_failed));
            return;
        }
        String ext = "png";
        if (type != null && type.contains("/")) {
            ext = type.substring(type.indexOf('/') + 1).replaceAll("[^a-zA-Z0-9]", "");
            if (ext.isEmpty()) ext = "png";
        }
        String name = "qureo-" + System.currentTimeMillis() + "." + ext;
        boolean ok = Downloads.writeBytes(this, name, type == null ? "image/png" : type, bytes);
        toast(ok ? getString(R.string.saved_to_downloads) : getString(R.string.download_failed));
    }

    /** Called from the page to hand over a blob or data URL it produced. */
    private final class Bridge {
        @JavascriptInterface
        public void saveDataUrl(String mimeType, String dataUrl) {
            runOnUiThread(() -> MainActivity.this.saveDataUrl(mimeType, dataUrl));
        }

        @JavascriptInterface
        public void failed() {
            runOnUiThread(() -> toast(getString(R.string.download_failed)));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        if (offlineShown) {
            finish();
            return;
        }
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        finish();
    }

    private void showOffline() {
        offlineShown = true;
        offlineView.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);
    }

    private void hideOffline() {
        offlineShown = false;
        offlineView.setVisibility(View.GONE);
    }

    private boolean isOnline() {
        if (connectivity == null) {
            return true;
        }
        Network network = connectivity.getActiveNetwork();
        if (network == null) {
            return false;
        }
        NetworkCapabilities caps = connectivity.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void watchNetwork() {
        if (connectivity == null) {
            return;
        }
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    if (offlineShown) {
                        hideOffline();
                        loadStartUrl();
                    }
                });
            }

            @Override
            public void onLost(Network network) {
                runOnUiThread(() -> {
                    if (!isOnline()) {
                        showOffline();
                    }
                });
            }
        };
        try {
            connectivity.registerDefaultNetworkCallback(networkCallback);
        } catch (Exception ignored) {
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        CookieManager.getInstance().flush();
        if (web != null) {
            web.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (web != null) {
            web.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (pushTick != null) {
            pushTick.removeCallbacksAndMessages(null);
            pushTick = null;
        }
        if (connectivity != null && networkCallback != null) {
            try {
                connectivity.unregisterNetworkCallback(networkCallback);
            } catch (Exception ignored) {
            }
        }
        if (web != null) {
            web.setWebChromeClient(null);
            web.loadUrl("about:blank");
            web.removeAllViews();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
