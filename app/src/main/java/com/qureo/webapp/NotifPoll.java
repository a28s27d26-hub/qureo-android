package com.qureo.webapp;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One poll of the Qureo notification feed: fetch, drop what was already handled,
 * show the rest. Shared by the in-app timer and the background worker.
 */
final class NotifPoll {

    private static final int LIMIT = 30;

    private NotifPoll() {
    }

    /** Returns how many notifications were new in this poll. */
    static int run(Context context, boolean notify) {
        Context app = context.getApplicationContext();
        String code = NotifStore.code(app);
        if (code.isEmpty()) {
            return 0;
        }
        NotifApi.Result result = NotifApi.fetch(code, LIMIT);
        if (!result.ok) {
            return 0;
        }

        Set<String> seen = NotifStore.seen(app);
        List<NotifApi.Item> fresh = new ArrayList<>();
        for (NotifApi.Item item : result.items) {
            if (!seen.contains(item.id)) {
                fresh.add(item);
            }
        }

        if (!NotifStore.hasBaseline(app, code)) {
            // First look at this account: remember what is already there and stay quiet,
            // otherwise a fresh install replays the whole history.
            NotifStore.setBaseline(app, code);
            NotifStore.markSeen(app, NotifStore.ids(result.items));
            Log.i(NotifApi.TAG, "baseline " + result.items.size() + " existing for " + code);
            return 0;
        }

        if (fresh.isEmpty()) {
            return 0;
        }
        if (notify && Notifier.allowed(app)) {
            for (NotifApi.Item item : fresh) {
                try {
                    Notifier.show(app, item);
                } catch (Throwable t) {
                    Log.i(NotifApi.TAG, "show failed: " + t);
                }
            }
        }
        NotifStore.markSeen(app, NotifStore.ids(fresh));
        Log.i(NotifApi.TAG, "new " + fresh.size() + " for " + code);
        return fresh.size();
    }

    /** Tells the server the user has seen everything, so the site badge clears too. */
    static void markAllRead(Context context) {
        final String code = NotifStore.code(context.getApplicationContext());
        if (code.isEmpty()) {
            return;
        }
        new Thread(() -> NotifApi.markAllRead(code), "qureo-notif-read").start();
    }
}
