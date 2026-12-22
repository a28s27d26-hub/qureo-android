# Notifications (polling)

The site exposes a small JSON feed for the app:

```
GET  https://qureo-portal.vercel.app/api/app/notifications?code=477815525&limit=30
POST https://qureo-portal.vercel.app/api/app/notifications/read   {"code":"...","all":true}
```

`code` is the 9 digit Qureo account. No cookie, no token, so the app can read it
while it is in the background.

## How the app uses it

1. **Which account.** The site keeps the code in page memory only, so the WebView gets a
   small script on every page load (`MainActivity.CAPTURE_JS`). It wraps `fetch`, reads the
   code out of `/api/user/check` and `/api/user/login`, and calls
   `QureoNative.setUserCode(...)`. A `/api/user/me` probe covers a session that was already
   signed in before this build. The code is stored in `qureo_notif` preferences.
2. **Polling.** Every 45 seconds while the screen is open (`MainActivity.startPolling`),
   and every 15 minutes in the background through WorkManager (`NotifWorker`, network
   constraint, unique periodic work `qureo-notif-poll`). Leaving the app also schedules one
   quick check a minute later (`qureo-notif-catchup`), so a new notification does not have
   to wait for the whole period.
3. **Showing.** `NotifPoll` drops ids it has already handled (`NotifStore`), then posts one
   Android notification per new item on the `qureo_updates` channel (high importance, tap
   opens the app on the gateway). The first poll for an account only records what is
   already there, so a fresh install does not replay the history.
4. **Read.** The app POSTs `read` with `all:true` whenever it comes to the front, so the
   badge in the site clears too.
5. **Permission.** `POST_NOTIFICATIONS` is requested once, on Android 13+. A refusal is
   remembered and never asked again; the app keeps working and the in-page bell still works.

## Why not FCM

The first build used Firebase Cloud Messaging. The site was then rebuilt by its own author
and no longer has `/api/push/register`, so the token had nowhere to go. The feed above is
the supported path, and the WebView cannot use Web Push, hence polling. Firebase was removed
from the app in 1.1.4.
