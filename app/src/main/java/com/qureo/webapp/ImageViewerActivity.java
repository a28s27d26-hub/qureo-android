package com.qureo.webapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;

/** Full screen viewer for an image the user received, with a save button. */
public class ImageViewerActivity extends Activity {

    public static final String EXTRA_URL = "image_url";

    private WebView web;
    private String imageUrl;
    private boolean pendingSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image);

        imageUrl = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_URL);
        web = findViewById(R.id.image_web);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        web.setBackgroundColor(0xFF000000);

        if (imageUrl != null) {
            web.loadUrl(imageUrl);
        }

        findViewById(R.id.close).setOnClickListener(v -> finish());
        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    private void save() {
        if (imageUrl == null) {
            return;
        }
        if (Downloads.needsStoragePermission(this)) {
            pendingSave = true;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1301);
            return;
        }
        Downloads.enqueue(this, imageUrl, web.getSettings().getUserAgentString(), null, null);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1301 && pendingSave && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingSave = false;
            Downloads.enqueue(this, imageUrl, web.getSettings().getUserAgentString(), null, null);
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
