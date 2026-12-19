package com.qureo.webapp;

import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import android.webkit.URLUtil;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Downloads and file saving shared by the app screens. */
final class Downloads {

    private Downloads() {
    }

    static boolean needsStoragePermission(Context context) {
        return Build.VERSION.SDK_INT < 29
                && context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED;
    }

    /** Hands an http(s) file to the system download manager so it lands in Downloads. */
    static void enqueue(Context context, String url, String userAgent, String contentDisposition, String mimeType) {
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            if (mimeType != null && !mimeType.isEmpty()) {
                request.setMimeType(mimeType);
            }
            if (userAgent != null) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) {
                request.addRequestHeader("Cookie", cookie);
            }
            request.setTitle(name);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager != null) {
                manager.enqueue(request);
            }
        } catch (Exception ignored) {
        }
    }

    /** Writes decoded bytes (a blob or data URL the page produced) into Downloads/Qureo. */
    static boolean writeBytes(Context context, String name, String mimeType, byte[] bytes) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                return Api29.write(context, name, mimeType, bytes);
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Qureo");
            if (!dir.exists() && !dir.mkdirs()) {
                return false;
            }
            File target = new File(dir, name);
            FileOutputStream out = new FileOutputStream(target);
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static final class Api29 {
        static boolean write(Context context, String name, String mimeType, byte[] bytes) throws Exception {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Qureo");
            Uri item = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (item == null) {
                return false;
            }
            OutputStream out = context.getContentResolver().openOutputStream(item);
            if (out == null) {
                return false;
            }
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            return true;
        }
    }
}
