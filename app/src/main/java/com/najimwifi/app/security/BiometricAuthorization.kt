package com.najimwifi.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.KeyPermanentlyInvalidatedException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Each proof requires a fresh strong biometric operation on a device-local key. */
internal interface BiometricAuthorization {
    suspend fun create(alias: String)
    suspend fun prove(alias: String, prompt: suspend (Signature) -> Signature): Boolean
    suspend fun delete(alias: String)
}

internal class KeystoreBiometricAuthorization : BiometricAuthorization {
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override suspend fun create(alias: String) = withContext(Dispatchers.IO) {
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build())
        }.generateKeyPair()
        Unit
    }

    override suspend fun prove(alias: String, prompt: suspend (Signature) -> Signature): Boolean {
        val (signer, verifier) = withContext(Dispatchers.IO) {
            val store = keys()
            val privateKey = store.getKey(alias, null) as? PrivateKey ?: error("أعد تفعيل البصمة")
            val publicKey = store.getCertificate(alias)?.publicKey ?: error("أعد تفعيل البصمة")
            val signer = try {
                Signature.getInstance("SHA256withECDSA").apply { initSign(privateKey) }
            } catch (_: KeyPermanentlyInvalidatedException) {
                error("تغير تسجيل البصمة؛ استخدم كلمة المرور ثم أوقف البصمة وأعد تفعيلها")
            }
            signer to
                Signature.getInstance("SHA256withECDSA").apply { initVerify(publicKey) }
        }
        val challenge = ByteArray(32).also(SecureRandom()::nextBytes)
        val authenticated = prompt(signer)
        if (authenticated !== signer) return false
        return withContext(Dispatchers.IO) {
            authenticated.update(challenge)
            verifier.update(challenge)
            verifier.verify(authenticated.sign())
        }
    }

    override suspend fun delete(alias: String) = withContext(Dispatchers.IO) {
        keys().deleteEntry(alias)
    }
}
