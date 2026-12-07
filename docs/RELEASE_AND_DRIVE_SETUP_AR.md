# تجهيز نشر نجم واي فاي — دليل مالك المشروع (خارج التطبيق)

## بناء مستقل

التطبيق مشروع Android/Gradle مستقل. المتطلبات: JDK 21، وAndroid SDK 36، وتوزيعة Gradle 9.6.1 المُشار إليها في Wrapper، ومصدر تبعيات Maven متاح. لا يُضاف مسار AAPT2 خاص بهاتف معين إلى ملفات المشروع.

تُخفى نافذة التشخيص وبصمة SHA-1 ورسائل إعداد OAuth التقنية في إصدار Release؛ وتبقى في Debug فقط. راجع Manifest المُدمج للإصدار قبل النشر للتحقق من غياب LogSender ومكونات الاختبار.

## توقيع Release

1. أنشئ أو استخدم شهادة توقيع إنتاجية مملوكة لك، واحفظها في مكان آمن. ضع نسخة مؤقتة منها باسم `release-keystore.jks` في جذر المشروع (مستبعد من Git).
2. انسخ `keystore.properties.example` إلى `keystore.properties`، واملأ `storeFile` و`storePassword` و`keyAlias` و`keyPassword`. الملف الناتج مستبعد من Git أيضًا.
3. شغّل فحوص Python واختبارات Gradle قبل إنتاج ملفات النشر.
4. نفّذ `./gradlew :app:assembleRelease :app:bundleRelease`. يفشل البناء عمدًا إذا لم تتوفر إعدادات التوقيع الحقيقية.
5. تحقق من توقيع `app-release.apk` عبر `apksigner verify --verbose --print-certs`، ومن AAB باستخدام `jarsigner -verify -strict`.
6. احتفظ بالمفتاح وبياناته منفصلين عن المشروع. لا ترفع مفتاحًا أو كلمات مرور إلى المستودع أو المحادثات.

يمكن استخدام GitHub Actions يدويًا من `Signed Android Release (manual)` داخل Environment محمي باسم `release`، بشرط توفير الأسرار التالية:

- `NAJIM_RELEASE_KEYSTORE_BASE64`: محتويات ملف JKS مشفرة Base64 (ليست بحد ذاتها تشفيرًا آمنًا؛ لذلك تُحفظ كسر GitHub).
- `NAJIM_RELEASE_STORE_PASSWORD`: كلمة مرور المخزن.
- `NAJIM_RELEASE_KEY_ALIAS`: الاسم المستعار للمفتاح.
- `NAJIM_RELEASE_KEY_PASSWORD`: كلمة مرور المفتاح.

هذا المسار يبني APK وAAB موقّعين ولا ينشرهما تلقائيًا على Google Play. عند اعتماد Play App Signing يجب إدارة شهادة App Signing وشهادة الرفع وفق تعليمات Play Console.

## Google Drive

البرنامج يتضمن كود OAuth عبر Google Identity Services و`drive.appdata` ونسخًا مشفرة بامتداد `.njbak` وتصفحًا واستعادةً وجدولةً باستخدام WorkManager. **هذه قدرة مصدرية وليست إثبات اتصال ناجح بالإنتاج**.

المطلوب خارج التطبيق: مشروع Google Cloud، وتفعيل Google Drive API، وتهيئة شاشة الموافقة، وعميل OAuth من نوع Android يطابق الحزمة `com.najimwifi.app` وبصمة SHA-1 لشهادة التطبيق المنشور. إذا اختلفت شهادة Google Play App Signing، سجّل بصمتها أيضًا. للمعلومات الإضافية راجع `docs/GOOGLE_DRIVE_OAUTH_SETUP_AR.md`.

## قبول الإصدار

- اجتياز `python3 scripts/verify_project.py` و`python3 scripts/check_publication_contract.py` وبقية فحوص المصدر.
- اجتياز اختبارات JVM ثم إنتاج Release موقّع وفحص Manifest والتوقيع ومحتويات الحزمة.
- اختبار إنشاء عميل وفئة، والتسليم، والمحاسبة، والتحصيل، وسلامة الديون على هاتف اختبار مع بيانات تجريبية.
- اختبار تصدير نسخة مشفرة، وفحصها واستعادتها على جهاز مستقل، ثم اختبار Drive (التفويض والرفع والتنزيل والاستعادة) والنسخ المجدول.
- اختبار التحديث من النسخة المنشورة السابقة بمفتاح التوقيع المعتمد؛ لا تستبدل التطبيق المثبت بتوقيع مختلف قبل التحقق من نقل البيانات.
- إعداد صفحة المتجر وسياسة الخصوصية وتصريحات Data safety ومراجعة متطلبات النشر في Google Play قبل الإطلاق.

**لا توجد في هذه الحزمة شهادة توقيع حقيقية أو حساب Google Cloud متصل، ولم يُجرَ تجميع Release أو اختبار Drive فعلي من داخل هذه البيئة.**
