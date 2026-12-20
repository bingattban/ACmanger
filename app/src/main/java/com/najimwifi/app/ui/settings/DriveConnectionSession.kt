package com.najimwifi.app.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CancellationException

/** In-memory connection shared by the app's screens; never persist an OAuth token. */
internal class DriveConnectionSession(account: String?) {
    val selectedAccount = mutableStateOf(account)
    val token = mutableStateOf<String?>(null)
    val authIssue = mutableStateOf<String?>(null)
    val checking = mutableStateOf(false)
    val manualAuthorizing = mutableStateOf(false)
    val manualTask = mutableStateOf(false)

    /** A saved account is not proof of access. Only a successful Drive request enables actions. */
    suspend fun connectSilently(
        authorize: suspend (String) -> String,
        verify: suspend (String) -> Unit,
        refresh: Boolean = false,
        authorizationFailure: (Exception) -> String
    ) {
        val accountName = selectedAccount.value ?: return
        if (checking.value || manualAuthorizing.value || manualTask.value || (!refresh && token.value != null)) return
        checking.value = true
        token.value = null
        authIssue.value = null
        try {
            val access = try {
                authorize(accountName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                authIssue.value = authorizationFailure(failure)
                return
            }
            try {
                verify(access)
                token.value = access
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                authIssue.value = driveVerificationFailure(failure)
            }
        } finally {
            checking.value = false
        }
    }
}

internal val LocalDriveConnectionSession = staticCompositionLocalOf<DriveConnectionSession?> { null }
