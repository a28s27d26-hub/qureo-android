package com.qureo.webapp;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the app remembers between launches: which Qureo account it is polling for and
 * which notifications it has already handled, so nothing is shown twice.
 */
final class NotifStore {

    private static final String PREFS = "qureo_notif";
    private static final String KEY_CODE = "user_code";
    private static final String KEY_SEEN = "seen_ids";
    private static final String KEY_BASELINE = "baseline_code";
    private static final String KEY_ASKED = "permission_asked";
    private static final int MAX_SEEN = 400;

    private NotifStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The 9 digit Qureo account the app polls for, or "" when nobody is signed in. */
    static String code(Context context) {
        String value = prefs(context).getString(KEY_CODE, "");
        return value == null ? "" : value;
    }

    static void setCode(Context context, String code) {
        if (code == null) {
            return;
        }
        String clean = code.replaceAll("[^0-9]", "");
        if (clean.length() != 9) {
            return;
        }
        SharedPreferences p = prefs(context);
        String previous = p.getString(KEY_CODE, "");
        SharedPreferences.Editor editor = p.edit().putString(KEY_CODE, clean);
        if (!clean.equals(previous)) {
            // A different account starts clean, so its old notifications are not replayed.
            editor.remove(KEY_SEEN).remove(KEY_BASELINE);
        }
        editor.apply();
        NotifWorker.schedule(context);
    }

    static void clearCode(Context context) {
        prefs(context).edit().remove(KEY_CODE).remove(KEY_SEEN).remove(KEY_BASELINE).apply();
    }

    static Set<String> seen(Context context) {
        Set<String> stored = prefs(context).getStringSet(KEY_SEEN, null);
        return stored == null ? new HashSet<String>() : new HashSet<>(stored);
    }

    static void markSeen(Context context, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        Set<String> seen = seen(context);
        seen.addAll(ids);
        while (seen.size() > MAX_SEEN) {
            String first = seen.iterator().next();
            seen.remove(first);
        }
        prefs(context).edit().putStringSet(KEY_SEEN, seen).apply();
    }

    /** True once the app has looked at this account at least once. */
    static boolean hasBaseline(Context context, String code) {
        return code.equals(prefs(context).getString(KEY_BASELINE, ""));
    }

    static void setBaseline(Context context, String code) {
        prefs(context).edit().putString(KEY_BASELINE, code).apply();
    }

    static boolean permissionAsked(Context context) {
        return prefs(context).getBoolean(KEY_ASKED, false);
    }

    static void setPermissionAsked(Context context) {
        prefs(context).edit().putBoolean(KEY_ASKED, true).apply();
    }

    static List<String> ids(List<NotifApi.Item> items) {
        List<String> out = new ArrayList<>();
        if (items != null) {
            for (NotifApi.Item item : items) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    out.add(item.id);
                }
            }
        }
        return out;
    }
}
