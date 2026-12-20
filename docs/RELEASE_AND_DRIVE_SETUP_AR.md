# تجهيز إصدار نجم واي فاي — دليل المالك

## سياسة الإصدار والتوقيع

- معرف التطبيق ثابت: `com.najimwifi.app`؛ الحد الأدنى Android 11 (API 30)، وcompile/target SDK 36. البناء الحالي JDK 21 وGradle Wrapper 9.6.1.
- الإصدار 1.2/3 يضيف الاتصال الصامت عند فتح التطبيق بعد نجاح تجربة 1.1/2 على الهاتف. الإصدار السابق بعد مراحل P0–P5: `versionName=1.1` و`versionCode=2`. الإصدار السابق المتحقق منه فعليًا هو 1.0/1: فُحص Manifest من APK الموقّع في [تشغيل P5 رقم 85](https://github.com/bingattban/ACmanger/actions/runs/50484744765)، artifact 17308842636، وتطابقت ملفات SHA256SUMS. لا توجد إصدارات أو وسوم منشورة في المستودع وقت الفحص. إذا وُزعت نسخة خارج GitHub برقم أحدث، لا توزع 1.1 قبل مقارنة رقمها وشهادتها.
- زيّد versionCode مرة لكل إصدار موزع، وversionName بحسب الإصدار المعلن؛ لا ترفع الأرقام على كل تعديل أو اختبار. لا تغيّر applicationId أو تعيد التوقيع بمفتاح بديل.
- SHA-256 العام لشهادة APK السابق: `0fb9c542fe7a90a9187a71391bca0964badb22624cdc2f9e1cc7e092660435b5`. يتحقق CI من تطابق شهادة مفتاح المالك وAPK النهائي وهذه الشهادة المرجعية. أي اختلاف يتطلب مراجعة المالك قبل التوزيع؛ لا تتجاوز الفحص أو تحذف التطبيق المثبت.
- المسار `Android CI` يشغّل Android Core وAndroid Release بالتوازي في GitHub Actions. داخل Release تُجرى الاختبارات قبل بناء Debug وRelease. يفحص CI Manifest الحزمتين وأرقام الإصدار والتوقيع وSHA-256، ويحفظ APK الوظيفيين مع SHA256SUMS.txt وRELEASE-INFO.txt. ملفات Actions ليست نشرًا عامًا ولا إثبات تثبيت على هاتف.

## البناء المحلي أو GitHub

1. استخدم مفتاح المالك الأصلي فقط. للبناء المحلي ضع نسخة منه في مكان آمن خارج التحكم بالإصدارات، واملأ قالب `keystore.properties.example` في الملف المستبعد `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword).
2. شغّل `./gradlew :app:lintDebug :app:testDebugUnitTest :app:testReleaseUnitTest`، ثم `./gradlew :app:assembleDebug :app:assembleRelease`. اختياريًا يمكن للمالك بناء AAB محليًا عبر `bundleRelease`، وليس جزءًا من توزيع Actions الحالي.
3. في GitHub Actions تُستخدم الأسرار `KEYSTORE_BASE64` و`KEYSTORE_PASSWORD` و`KEY_ALIAS` و`KEY_PASSWORD`. لا ترفع المفاتيح أو كلمات المرور إلى المستودع أو المحادثة.
4. راجع Artifact باسم `ACmanger-debug-and-owner-signed-release`: تحقق عبر `sha256sum -c SHA256SUMS.txt`، و`apksigner verify --verbose --print-certs ACmanger-release.apk`، وقارن معلومات الحزمة بالإصدار المتوقع. لا تستخدم Debug كتحديث لنسخة Release؛ التوقيع مختلف عادةً.
5. Release يستخدم R8، ولا يعرض لوحة التشخيص أو بصمة OAuth في الواجهة؛ Debug يحتفظ بهما للاختبار. لا يوجد نشر آلي أو خدمة تحديث داخل التطبيق.

## القبول قبل التوزيع

- تحقق من نجاح Core وRelease على SHA واحد ووجود نتائج المحاكي والنسختين الموقّعتين. نتائج P5 المثبتة: الاختبارات، فحص تقارير المحاكي، بناء R8 والتوقيع وSHA-256 نجحت. نتائج P6 تُعتمد من تشغيل طلب الدمج نفسه؛ لا تُفترض مسبقًا.
- نفّذ بروتوكول الجهازين والتحديث والاستعادة في [SITE_UI_ACCEPTANCE_AR.md](SITE_UI_ACCEPTANCE_AR.md). التحديث الميداني فوق النسخة الموزعة السابقة، البصمة الحقيقية، واستعادة جهاز ثانٍ وDrive ما زالت بانتظار اختبار فعلي. لا توزع فوق بيانات تشغيل قبل ذلك.
- إعداد Drive المنفصل في [GOOGLE_DRIVE_OAUTH_SETUP_AR.md](GOOGLE_DRIVE_OAUTH_SETUP_AR.md)؛ الحزمة والشهادة وحساب Google يجب أن تتوافق. لا يلزم طلب صلاحية Drive كاملة أو إنشاء منصة توزيع جديدة.
