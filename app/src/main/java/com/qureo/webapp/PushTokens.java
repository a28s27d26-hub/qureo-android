package com.qureo.webapp;

import android.content.Context;
import android.content.SharedPreferences;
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

    /** A stable id for this install, so a new FCM token replaces the old one. */
    static String deviceId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("qureo_push", Context.MODE_PRIVATE);
        String id = prefs.getString("device_id", "");
        if (id == null || id.isEmpty()) {
            id = java.util.UUID.randomUUID().toString();
            prefs.edit().putString("device_id", id).apply();
        }
        return id;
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
                        + app.getPackageName() + "\",\"deviceId\":\"" + deviceId(app) + "\"}";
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
