package com.najimwifi.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.najimwifi.app.backup.DriveHttpException
import com.najimwifi.app.backup.DriveFailureReason
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.formatGroupedNumber
import java.io.IOException

internal fun driveVerificationFailure(failure: Exception): String = when (failure) {
    is DriveHttpException -> when (failure.status) {
        401 -> "انتهت صلاحية الاتصال بـ Google Drive؛ أعد الربط."
        403 -> when (failure.reason) {
            DriveFailureReason.API_DISABLED -> "تم التفويض، لكن Google Drive API غير مفعّلة أو غير متاحة في مشروع Google Cloud المرتبط بالتطبيق (403). راجع تفعيل الخدمة."
            DriveFailureReason.SCOPE_INSUFFICIENT -> "تم التفويض، لكن الصلاحية الممنوحة لا تكفي للوصول إلى مجلد النسخ (403). أعد الربط ووافق على صلاحية التطبيق."
            DriveFailureReason.ACCOUNT_POLICY -> "تم التفويض، لكن سياسة الحساب أو صلاحياته تمنع الوصول (403). جرّب حسابًا آخر أو راجع مسؤول الحساب."
            DriveFailureReason.QUOTA -> "تم التفويض، لكن Google Drive رفض الطلب بسبب حد الاستخدام أو المساحة (403). تحقق من الحساب وحاول لاحقًا."
            DriveFailureReason.UNKNOWN -> "تم التفويض، لكن تعذر الوصول إلى مجلد النسخ في Google Drive (403). تحقق من تفعيل Drive API وصلاحية الحساب."
        }
        429 -> "تجاوزت الطلبات الحد المسموح مؤقتًا. أعد المحاولة لاحقًا."
        in 500..599 -> "خدمة Google Drive غير متاحة مؤقتًا. أعد المحاولة."
        else -> "تعذر التحقق من مجلد النسخ في Google Drive. أعد المحاولة."
    }
    is IOException -> "تعذر التحقق من الاتصال بـ Google Drive. تحقق من الإنترنت وأعد المحاولة."
    else -> "تعذر التحقق من مجلد النسخ في Google Drive. أعد المحاولة."
}

@Composable
internal fun DriveConnectionStatusCard(
    authorizing: Boolean,
    verifying: Boolean,
    verified: Boolean,
    hasFailure: Boolean,
    versionCount: Int?
) {
    val status = when {
        verifying -> "جارٍ التحقق من الوصول إلى مجلد النسخ"
        authorizing -> "بانتظار اكتمال تفويض Google"
        hasFailure -> "لم يتم تأكيد الاتصال"
        verified -> "تم التحقق من الاتصال بـ Google Drive"
        else -> "لم يُتحقق من الاتصال في هذه الجلسة"
    }
    val successful = verified && !authorizing && !verifying && !hasFailure
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (successful) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = najimCardBorder()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                status,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = when {
                    successful -> MaterialTheme.colorScheme.onPrimaryContainer
                    hasFailure -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            if (successful) {
                Text(
                    if (versionCount != null) "عدد النسخ المتاحة: ${formatGroupedNumber(versionCount.toLong())}"
                    else "يمكنك عرض النسخ أو استعادتها عند الحاجة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else if (!authorizing && !verifying && !hasFailure) {
                Text(
                    "اربط حساب Google أول مرة؛ سيتصل التطبيق تلقائيًا عند فتحه لاحقًا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
