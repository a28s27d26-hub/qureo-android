# Push notifications (Firebase Cloud Messaging)

Live: the site sends, both apps receive. Project `qureo-d44d1` (Spark plan, no Analytics).

| Field | Value |
| --- | --- |
| Project ID | `qureo-d44d1` |
| Project number (sender id) | `94871788830` |
| Qureo app | `com.qureo.portal` — `1:94871788830:android:9a0d1453ef90d0b7fe7d0f` |
| Qureo Admin app | `com.qureo.portal.admin` — `1:94871788830:android:962871c00333fb1cfe7d0f` |
| Service account | `firebase-adminsdk-fbsvc@qureo-d44d1.iam.gserviceaccount.com` |

`app/google-services.json` holds the client config (not a secret; it ships in the APK).
The service account key lives in the vault ("Qureo FCM service account") and in the
`FCM_SERVICE_ACCOUNT` environment variable of the Vercel project and of this repo's
Actions secrets. Never commit it.

## How it fits together

1. The app asks Firebase for its token and POSTs it to `/api/push/register` with the
   session cookie and a per-install `deviceId`. It re-sends on a timer, because the site
   signs in without a page reload.
2. The server stores one row per install in `push_tokens` (a new token for the same
   device replaces the old one, so a phone never rings twice for one event).
3. `lib/push.js` signs a JWT with the service account, swaps it for an access token and
   calls FCM HTTP v1. Every send is best effort: a failure never breaks the API call.
4. The four moments that notify:
   - a user creates a request: the admin app ("طلب جديد")
   - the agent claims it: that user ("بدأنا نحل طلبك")
   - it completes or fails: that user ("طلبك خلص" / "الطلب وقف")
   - the admin opens a new chapter: that user ("فصل جديد اتفتح")

`/api/agent/*` is unchanged: same routes, same agent key, same responses.
