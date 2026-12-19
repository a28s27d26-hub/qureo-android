# Qureo Android

تطبيقان أندرويد لموقع Qureo، كل واحد WebView بيفتح الموقع نفسه (مش نسخة منه).

| التطبيق | الباكدج | بيفتح |
| --- | --- | --- |
| Qureo | `com.qureo.portal` | https://qureo-portal.vercel.app |
| Qureo Admin | `com.qureo.portal.admin` | https://qureo-portal.vercel.app/admin |

## اللي التطبيق بيعمله

- أيقونة وشاشة بداية بهوية Qureo (البنفسجي `#7C5CFF` على `#0A0B10`).
- كوكيز محفوظة على القرص، فجلسة الأدمن (90 يوم) تفضل شغالة بعد إغلاق التطبيق.
- زرار الرجوع يرجع في تاريخ الموقع، ولو مفيش صفحات ورا يقفل التطبيق.
- شاشة "مفيش اتصال" وزرار "حاول تاني" بدل صفحة الخطأ البيضا، وبترجع لوحدها أول ما النت يرجع.
- الصور اللي بتوصل في الطلب: ضغطة طويلة تفتحها في شاشة كاملة أو تحفظها، والتحميل بيروح للتنزيلات.
- الملفات والروابط الخارجية بتفتح في المتصفح.
- شاشة كاملة من غير شريط عنوان، وأندرويد 8 (API 26) وأحدث.

## البناء

GitHub Actions بيبني الـ APKين وبيجربهم على إيموليتور (API 30 و API 26) قبل ما ينشرهم في Releases:

```
gradle :app:assembleUserDebug :app:assembleAdminDebug
```

الملفات: `app/build/outputs/apk/user/debug/app-user-debug.apk` و `app/build/outputs/apk/admin/debug/app-admin-debug.apk`.
