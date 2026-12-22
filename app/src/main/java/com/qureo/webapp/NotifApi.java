package com.qureo.webapp;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Talks to the Qureo notification API the site exposes for the app. */
final class NotifApi {

    static final String TAG = "QureoNotif";
    private static final String BASE = "https://qureo-portal.vercel.app";
    private static final String LIST = BASE + "/api/app/notifications";
    private static final String READ = BASE + "/api/app/notifications/read";

    private NotifApi() {
    }

    static final class Item {
        String id;
        String kind;
        String title;
        String body;
        String at;
        boolean read;
    }

    static final class Result {
        boolean ok;
        int status;
        int unread;
        List<Item> items = new ArrayList<>();
    }

    static Result fetch(String code, int limit) {
        Result result = new Result();
        HttpURLConnection connection = null;
        try {
            URL url = new URL(LIST + "?code=" + code + "&limit=" + limit);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Qureo-Android");
            result.status = connection.getResponseCode();
            String body = read(connection);
            if (result.status != 200 || body.isEmpty()) {
                Log.i(TAG, "list status " + result.status);
                return result;
            }
            JSONObject json = new JSONObject(body);
            result.ok = json.optBoolean("ok", false);
            result.unread = json.optInt("unread", 0);
            JSONArray array = json.optJSONArray("notifications");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject row = array.optJSONObject(i);
                    if (row == null) {
                        continue;
                    }
                    Item item = new Item();
                    item.id = row.optString("id", "");
                    item.kind = row.optString("kind", "");
                    item.title = row.optString("title", "");
                    item.body = row.optString("body", "");
                    item.at = row.optString("at", "");
                    item.read = row.optBoolean("read", false);
                    if (!item.id.isEmpty()) {
                        result.items.add(item);
                    }
                }
            }
        } catch (Exception e) {
            Log.i(TAG, "list failed: " + e);
            result.ok = false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
        return result;
    }

    /** Marks everything read for the account, so the app and the site agree. */
    static boolean markAllRead(String code) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(READ);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("User-Agent", "Qureo-Android");
            byte[] payload = ("{\"code\":\"" + code + "\",\"all\":true}").getBytes(StandardCharsets.UTF_8);
            OutputStream out = connection.getOutputStream();
            try {
                out.write(payload);
            } finally {
                out.close();
            }
            int status = connection.getResponseCode();
            read(connection);
            Log.i(TAG, "read status " + status);
            return status == 200;
        } catch (Exception e) {
            Log.i(TAG, "read failed: " + e);
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String read(HttpURLConnection connection) {
        try {
            InputStream stream = connection.getResponseCode() >= 400
                    ? connection.getErrorStream() : connection.getInputStream();
            if (stream == null) {
                return "";
            }
            StringBuilder text = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    text.append(line);
                }
            } finally {
                reader.close();
            }
            return text.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
