package com.najimwifi.app.backup

/** Human-readable OAuth diagnostics without exposing tokens, accounts, or intent contents. */
internal object DriveAuthMessages {
    fun googleStatus(code: Int): String = when (code) {
        10 -> "إعدادات Google غير متطابقة مع التطبيق. راجع Android OAuth Client واسم الحزمة وبصمة SHA-1 لشهادة التوقيع."
        7 -> "تعذر الاتصال بخدمة Google. تحقق من الإنترنت وأعد المحاولة."
        8, 13 -> "حدث خطأ داخلي في خدمات Google. أعد المحاولة بعد تحديث Google Play services."
        16 -> "أُلغي التفويض قبل اكتماله. تأكد من اختيار الحساب والموافقة على الصلاحية."
        17, 4 -> "تعذر الاتصال بحساب Google. تحقق من خدمات Google والحساب الموجود على الجهاز."
        2, 3 -> "خدمات Google Play غير محدثة أو معطّلة؛ حدّثها أو فعّلها أولًا."
        else -> "تعذر إكمال تفويض Google Drive. راجع رمز الخطأ في سجل التشخيص."
    }

    /** Production messages only: no OAuth configuration hints or raw API status codes. */
    fun productionStatus(code: Int): String = when (code) {
        7 -> "تعذر الاتصال بخدمات Google. تحقق من الإنترنت وأعد المحاولة."
        8, 13 -> "تعذر الاتصال بخدمات Google حاليًا. أعد المحاولة لاحقًا."
        16 -> "لم تكتمل الموافقة على ربط حساب Google."
        17, 4 -> "تعذر الاتصال بحساب Google. تحقق من الحساب وخدمات Google."
        2, 3 -> "يرجى تحديث خدمات Google Play وإعادة المحاولة."
        else -> "تعذر ربط Google Drive. أعد المحاولة لاحقًا."
    }

    fun activityCanceled(): String =
        "عادت نافذة Google دون موافقة مكتملة. قد تكون أُغلقت أو تعذر تفويض الحساب. " +
            "راجع إعداد OAuth وبصمة SHA-1، ثم أعد المحاولة."
}
