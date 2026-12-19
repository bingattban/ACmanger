package com.najimwifi.app.ui.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.Signature
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal fun biometricAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
        BiometricManager.BIOMETRIC_SUCCESS

/** No device-PIN fallback here: fallback is the existing application password. */
internal suspend fun requestBiometric(activity: FragmentActivity, signature: Signature): Signature =
    suspendCancellableCoroutine { continuation ->
        if (!biometricAvailable(activity)) {
            continuation.resumeWithException(IllegalStateException("البصمة الآمنة غير متاحة؛ استخدم كلمة المرور"))
            return@suspendCancellableCoroutine
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (continuation.isActive) continuation.resumeWithException(
                        IllegalStateException("لم تكتمل المصادقة بالبصمة؛ استخدم كلمة المرور"))
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!continuation.isActive) return
                    val proven = result.cryptoObject?.signature
                    if (proven === signature) continuation.resume(signature)
                    else continuation.resumeWithException(IllegalStateException("تعذر التحقق من البصمة"))
                }
            })
        continuation.invokeOnCancellation {
            ContextCompat.getMainExecutor(activity).execute { prompt.cancelAuthentication() }
        }
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle("التحقق بالبصمة")
            .setSubtitle("استخدم القياسات الحيوية الآمنة للجهاز")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("إلغاء واستخدام كلمة المرور")
            .build(), BiometricPrompt.CryptoObject(signature))
    }
