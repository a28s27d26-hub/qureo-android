# Firebase (push notifications)

Project created for Qureo push notifications.

| Field | Value |
| --- | --- |
| Project name | Qureo |
| Project ID | `qureo-d44d1` |
| Project number (FCM sender ID) | `94871788830` |
| Plan | Spark (no cost) |
| Google Analytics | off |
| Gemini in Firebase | off |

Registered Android apps:

| App | Package | App ID |
| --- | --- | --- |
| Qureo | `com.qureo.portal` | `1:94871788830:android:9a0d1453ef90d0b7fe7d0f` |
| Qureo Admin | `com.qureo.portal.admin` | `1:94871788830:android:962871c00333fb1cfe7d0f` |

Service account for server-side sending:
`firebase-adminsdk-fbsvc@qureo-d44d1.iam.gserviceaccount.com`

## Still to do

1. Read the Android API key for the project (Google Cloud console hides it behind its
   Terms of Service dialog, which the account owner has to accept once).
2. Write `app/google-services.json` from the project id, project number, both app IDs and
   the API key, then enable the Google services plugin and `firebase-messaging` in the app.
3. Create a service account key for server-side sending and keep it in the vault; the
   Vercel deployment reads it from its environment.
4. Register device tokens from the app (user app and admin app) against the portal account,
   and send from the site's API when a request starts, finishes, or a new chapter opens.
   `/api/agent/*` must not change.
