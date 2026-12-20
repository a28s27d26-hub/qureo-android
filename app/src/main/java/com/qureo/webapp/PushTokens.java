package com.qureo.webapp;

import android.content.Context;
import android.util.Log;
import android.webkit.CookieManager;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Hands the FCM device token to the Qureo API, using the session the WebView already has. */
final class PushTokens {

    static final String TAG = "QureoPush";

    private PushTokens() {
    }

    static void register(Context context, String token) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                String cookie = CookieManager.getInstance().getCookie(BuildConfig.START_URL);
                URL endpoint = new URL(new URL(BuildConfig.START_URL), "/api/push/register");
                connection = (HttpURLConnection) endpoint.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                if (cookie != null) {
                    connection.setRequestProperty("Cookie", cookie);
                }
                String body = "{\"token\":\"" + token + "\",\"platform\":\"android\",\"app\":\""
                        + app.getPackageName() + "\"}";
                OutputStream out = connection.getOutputStream();
                try {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                } finally {
                    out.close();
                }
                Log.i(TAG, "register status " + connection.getResponseCode());
            } catch (Exception e) {
                Log.i(TAG, "register failed: " + e);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }, "qureo-push-register").start();
    }
}
