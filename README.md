# ديوني (Diwani)

تطبيق أندرويد عربي لإدارة الديون والمعاملات المالية للأفراد والمحلات الصغيرة — يعمل بدون إنترنت ويحفظ البيانات محلياً على الجهاز.

- **المستودع:** https://github.com/zeezu20/dyony
- **آخر إصدار:** https://github.com/zeezu20/dyony/releases/latest
- **الحزمة:** `com.aistudio.diwani.kdqyzw`
- **اللغة/الواجهة:** عربية (RTL) بخط Cairo

## ما الذي يقدمه التطبيق

- **العملاء/الأطراف:** إضافة عميل، عرض الرصيد، سجل المعاملات، مشاركة كشف حساب PDF.
- **الديون والمعاملات:** تسجيل دين/دفعة مع التاريخ والملاحظة، وتعديل/حذف مع تحديث الرصيد.
- **نافذة دفعة آمنة:** حقل مبلغ فارغ عند الفتح، منع القيم غير الصالحة/السالبة/الأكبر من المتبقي، ومنع الحفظ المزدوج.
- **الفواتير (OCR محلي):** مسح صورة فاتورة واستخراج المبلغ/التاريخ/الاسم على الجهاز باستخدام Tesseract (عربي + إنجليزي) بدون رفع البيانات.
- **المصاريف:** شجرة قابلة للطي (سنة ▾ ← شهر ▾ ← مصاريف الشهر) مع إجماليات.
- **نسخ احتياطي/استعادة:** تصدير واستيراد بيانات JSON محلياً.
- **سجل الإصدارات / ما الجديد:** بطاقة “ما الجديد” تظهر مرة واحدة بعد كل تحديث، وسجل إصدارات داخل الإعدادات.
- **تحديثات داخل التطبيق:** فحص GitHub Releases وإشعار عند توفر إصدار أحدث.

## الخصوصية والعمل بدون إنترنت

- بيانات الديون والفواتير وOCR تعمل **محلياً بالكامل** على الجهاز.
- لا توجد خدمة سحابية للبيانات.
- صلاحية الإنترنت تُستخدم فقط لـ **فحص/تنزيل تحديثات GitHub Releases** (ميزة التحديث).

## التحديثات (كيف تصل للمستخدم؟)

نعم — التطبيق يحتوي نظام تحديث مدمج (من إصدار 1.094+):

1. **فحص تلقائي:** `WorkManager` يفحص آخر إصدار على GitHub كل 6 ساعات (عند توفر اتصال بالشبكة). كما يتم جدولة الفحص عند فتح التطبيق.
2. **إشعار:** إذا وُجد إصدار أحدث من إصدار التطبيق المثبّت، يظهر إشعار “تحديث جديد لديوني”.
3. **داخل التطبيق:** عند فتح التطبيق يظهر حوار التحديث (إذا كان هناك إصدار معلّق)، ويمكن أيضاً الضغط على **الإعدادات ← التحقق من وجود تحديث**.
4. **التنزيل والتثبيت:** يحمّل ملف `.apk` من Latest Release ثم يفتح مثبت أندرويد (قد يطلب السماح بالتثبيت من هذا المصدر).

### شروط نجاح التحديث

- أن يكون على الجهاز إصدار يحتوي نظام التحديث (1.094+).
- نشر Release جديد على GitHub مع وسم إصدار مثل `v1.096` وإرفاق ملف `.apk`.
- رقم `versionName` في الـ APK الجديد أعلى من المثبّت (المقارنة رقمية).
- **نفس توقيع التطبيق:** لا يمكن تحديث APK موقّع بمفتاح مختلف.
  - قناة **release** (الموصى بها للنشر): موقّعة بـ `my-upload-key.jks`.
  - قناة **debug** (للاختبار): موقّعة بـ `debug.keystore`.
  - لا تخلط القناتين على نفس الجهاز.

## نشر تحديث جديد (للمطور)

1. عدّل `val appVersion` في `app/build.gradle.kts` (مثال: `1.096`).
2. أضف إدخال الإصدار في أعلى `app/src/main/assets/changelog.json`.
3. ابنِ واختبر:
   ```bash
   export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
   export ANDROID_HOME=/opt/android-sdk
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```
4. ابنِ نسخة release موقّعة وانشرها:
   ```bash
   export STORE_PASSWORD=...   # أو local.properties
   export KEY_PASSWORD=...
   ./release.sh
   ```
   سينشئ `release.sh` ملاحظات الإصدار من `changelog.json` ويرفع `app-release.apk` إلى GitHub Release (`v<version>`).

> راجع `RELEASE.md` لتفاصيل التوقيع والنشر.

## بناء المشروع (Manjaro / Arch)

```bash
sudo pacman -S jdk21-openjdk
# Android SDK (مثال): yay -S android-sdk android-sdk-platform-tools android-sdk-build-tools
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME=/opt/android-sdk
./gradlew :app:assembleDebug
```

المخرجات:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

## هيكل المستودع

```text
app/                  كود تطبيق أندرويد (Compose + Room + WorkManager)
  src/main/assets/    changelog.json + نماذج Tesseract
  src/main/java/     data/ ui/ utils/
gradle/               Gradle wrapper/config
release.sh            بناء release موقّع + نشر GitHub Release
RELEASE.md            خطوات الإصدار
tasks/                ملاحظات/مهام تطوير داخلية
public/               أصول/صور قديمة (غير مطلوبة لبناء Android)
```

ملفات محلية **غير مرفوعة** (مستبعدة بـ `.gitignore`): `local.properties`, `*.jks`, `debug.keystore`, `.env`, `build/`.

## الترخيص

لم يتم تحديد ترخيص بعد. أضف ملف `LICENSE` إذا رغبت بتحديد رخصة الاستخدام.
