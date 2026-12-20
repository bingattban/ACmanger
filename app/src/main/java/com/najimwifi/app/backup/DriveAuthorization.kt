package com.najimwifi.app.backup

import android.accounts.Account
import android.content.Context
import com.google.android.gms.common.AccountPicker
import com.najimwifi.app.BuildConfig
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Only the hidden, app-owned Drive folder is requested. No tokens are stored. */
class DriveAuthorization(context: Context) {
    companion object {
        const val APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }

    private val app = context.applicationContext
    private val client by lazy { Identity.getAuthorizationClient(app) }
    private val accountPrefs = app.getSharedPreferences("najim_drive_account", Context.MODE_PRIVATE)

    fun selectedAccount(): String? = accountPrefs.getString("account", null)?.takeIf { it.isNotBlank() }

    fun rememberSelectedAccount(accountName: String) {
        require(accountName.isNotBlank())
        check(accountPrefs.edit().putString("account", accountName).commit()) {
            "تعذر حفظ الحساب المختار"
        }
    }

    fun accountPickerIntent(): Intent = AccountPicker.newChooseAccountIntent(
        AccountPicker.AccountChooserOptions.Builder()
            .setAllowableAccountsTypes(listOf("com.google"))
            .setAlwaysShowAccountPicker(true)
            .build()
    )

    internal fun request(accountName: String): AuthorizationRequest {
        require(accountName.isNotBlank()) { "اختر حساب Google أولًا" }
        return AuthorizationRequest.builder()
            .setAccount(Account(accountName, "com.google"))
            .setRequestedScopes(listOf(Scope(APPDATA_SCOPE)))
            .build()
    }

    fun authorize(
        accountName: String,
        resolve: (IntentSenderRequest) -> Unit,
        success: (String) -> Unit,
        failure: (String, Int?) -> Unit
    ) {
        client.authorize(request(accountName))
            .addOnSuccessListener { result ->
                try {
                    if (result.hasResolution()) {
                        val pending = requireNotNull(result.pendingIntent)
                        resolve(IntentSenderRequest.Builder(pending.intentSender).build())
                    } else {
                        success(token(result))
                    }
                } catch (e: Exception) { failure(describeError(e), statusCode(e)) }
            }
            .addOnFailureListener { failure(describeError(it), statusCode(it)) }
    }

    fun finishAuthorization(data: Intent?): String {
        val result = client.getAuthorizationResultFromIntent(
            requireNotNull(data) { "لم يكتمل تفويض Google Drive" }
        )
        return token(result)
    }


    /** User-facing diagnostics; never include access tokens, emails or intent extras. */
    fun describeError(error: Throwable): String {
        val api = error as? ApiException
        if (api != null) {
            return if (BuildConfig.DEBUG) {
                "${DriveAuthMessages.googleStatus(api.statusCode)} (Google: ${api.statusCode})"
            } else {
                DriveAuthMessages.productionStatus(api.statusCode)
            }
        }
        if (!BuildConfig.DEBUG) return "تعذر الاتصال بـGoogle Drive. أعد المحاولة."
        return when (error) {
            is IllegalArgumentException, is IllegalStateException ->
                "تعذر إكمال تفويض Drive: ${error.javaClass.simpleName}. راجع سجل التشخيص وإعدادات OAuth."
            else -> "تعذر الاتصال بـGoogle Drive (${error.javaClass.simpleName.take(40)}). أعد المحاولة."
        }
    }

    fun statusCode(error: Throwable): Int? = (error as? ApiException)?.statusCode

    fun canceledMessage(): String =
        if (BuildConfig.DEBUG) DriveAuthMessages.activityCanceled()
        else "لم تكتمل الموافقة على ربط Google Drive."

    internal fun silentFailureMessage(error: Exception): String =
        if (error is IllegalArgumentException && error.message?.startsWith("AUTH_REQUIRED:") == true)
            "يتطلب Google موافقتك مجددًا. اضغط الاتصال بـ Google Drive عند الحاجة."
        else describeError(error)

    /** Background workers and app startup may reuse an existing grant but never display consent UI. */
    suspend fun tokenWithoutUi(accountName: String): String = suspendCancellableCoroutine { continuation ->
        client.authorize(request(accountName))
            .addOnSuccessListener { result ->
                if (!continuation.isActive) return@addOnSuccessListener
                try {
                    require(!result.hasResolution()) {
                        "AUTH_REQUIRED: افتح الإعدادات ووافق على صلاحية Google Drive"
                    }
                    continuation.resume(token(result))
                } catch (e: Exception) { continuation.resumeWithException(e) }
            }
            .addOnFailureListener {
                if (continuation.isActive) continuation.resumeWithException(it)
            }
    }

    private fun token(result: AuthorizationResult): String {
        require(APPDATA_SCOPE in result.grantedScopes.orEmpty()) {
            "لم يمنح المستخدم صلاحية مجلد النسخ الخاص بالتطبيق"
        }
        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: error("لم تُصدر Google رمز وصول صالحًا")
    }
}
