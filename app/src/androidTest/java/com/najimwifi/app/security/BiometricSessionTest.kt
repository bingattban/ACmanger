package com.najimwifi.app.security

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.security.Signature
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Simulated proof outcome at the production session boundary; not a real fingerprint test. */
@RunWith(AndroidJUnit4::class)
class BiometricSessionTest {
    @Test fun passwordEnrollmentProofFallbackRestartAndRevocation() = runBlocking {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(base.cacheDir, "auth-test-" + UUID.randomUUID()).apply { mkdirs() }
        val isolated = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getNoBackupFilesDir(): File = directory
        }
        val authorization = object : BiometricAuthorization {
            val keys = mutableSetOf<String>()
            var success = false
            override suspend fun create(alias: String) { keys.add(alias) }
            override suspend fun prove(alias: String, prompt: suspend (Signature) -> Signature) =
                alias in keys && success
            override suspend fun delete(alias: String) { keys.remove(alias) }
        }
        val unusedPrompt: suspend (Signature) -> Signature = { error("Simulation must not open a prompt") }
        try {
            val first = LoginSessionManager(isolated, authorization)
            first.initialize()
            first.onForeground()
            first.activate("owner", "Password1234", LockPolicy.IMMEDIATE)
            assertTrue(runCatching { first.enableBiometric("incorrect", unusedPrompt) }.isFailure)
            assertTrue(runCatching { first.enableBiometric("Password1234", unusedPrompt) }.isFailure)
            assertFalse(first.state.value.biometricEnabled)
            assertTrue(authorization.keys.isEmpty())
            authorization.success = true
            first.enableBiometric("Password1234", unusedPrompt)
            assertTrue(first.state.value.biometricEnabled)
            first.onBackground()
            assertTrue(first.state.value.locked)
            first.onForeground()
            authorization.success = false
            assertTrue(runCatching { first.unlockBiometric(unusedPrompt) }.isFailure)
            assertTrue(first.state.value.locked)
            first.unlock("owner", "Password1234")
            val restored = LoginSessionManager(isolated, authorization)
            restored.initialize()
            restored.onForeground()
            assertTrue(restored.state.value.locked)
            authorization.success = true
            restored.unlockBiometric(unusedPrompt)
            assertFalse(restored.state.value.locked)
            restored.disableBiometric()
            restored.lockNow()
            assertTrue(runCatching { restored.unlockBiometric(unusedPrompt) }.isFailure)
            assertTrue(authorization.keys.isEmpty())
            restored.unlock("owner", "Password1234")
            assertFalse(restored.state.value.locked)
        } finally {
            directory.deleteRecursively()
        }
    }
}
