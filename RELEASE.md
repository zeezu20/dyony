# خطوات إصدار نسخة جديدة

1. عدّل `val appVersion` في `app/build.gradle.kts` (مثلاً من `1.093` إلى `1.094`). `versionCode` يُحسب تلقائياً: `major × 1000 + minor`.
2. أضف إدخالاً جديداً **في أعلى** `app/src/main/assets/changelog.json` للإصدار الجديد (added / fixed / improved). البناء يتوقف إن لم يكن هناك إدخال للإصدار عند تشغيل `release.sh`.
3. تأكد أن `GITHUB_REPO` في `app/src/main/java/com/example/utils/UpdateConfig.kt` يشير إلى المستودع العام الصحيح.
4. اضبط متغيرات التوقيع (موجودة أيضاً في `local.properties`، وهي مستبعدة من Git):
   - `STORE_PASSWORD` و `KEY_PASSWORD` (أو `local.properties` مفاتيح `store.password` / `key.password`)
   - `KEYSTORE_PATH` اختياري؛ الافتراضي `my-upload-key.jks` في جذر المشروع.
5. ابنِ النسخة الموقّعة: `./gradlew :app:assembleRelease`.
6. أنشئ الإصدار وارفع الـ APK:
   ```bash
   ./release.sh
   ```
   أو يدوياً:
   ```bash
   gh release create v1.094 app/build/outputs/apk/release/app-release.apk \
     --title "v1.094" --notes-file /path/to/release-notes.md
   ```
7. تحقق أن رابط الـ APK في الإصدار يعمل وأن التطبيق يكتشف التحديث من نسخة أقدم.

> تحذير: احتفظ بـ `my-upload-key.jks` وكلمات المرور بنسخة احتياطية آمنة. فقدانها يعني استحالة تحديث المستخدمين الحاليين لأن توقيع الـ APK سيتغير.
