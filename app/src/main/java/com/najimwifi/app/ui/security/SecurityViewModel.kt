package com.najimwifi.app.ui.security

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.najimwifi.app.security.LockPolicy
import com.najimwifi.app.security.LoginSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

data class SecurityUiState(
    val configured: Boolean = false,
    val locked: Boolean = true,
    val ready: Boolean = false,
    val username: String = "",
    val policy: LockPolicy = LockPolicy.OFF,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val biometricEnabled: Boolean = false
)

class SecurityViewModel(private val manager: LoginSessionManager) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val message = MutableStateFlow<String?>(null)
    private var biometricJob: Job? = null

    val state: StateFlow<SecurityUiState> = combine(
        manager.state, busy, error, message
    ) { session, isBusy, issue, notice ->
        SecurityUiState(
            configured = session.configured,
            locked = session.locked,
            ready = session.ready,
            username = session.username,
            policy = session.policy,
            busy = isBusy,
            error = session.storageError ?: issue,
            message = notice,
            biometricEnabled = session.biometricEnabled
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SecurityUiState(
            configured = manager.state.value.configured,
            locked = manager.state.value.locked,
            ready = manager.state.value.ready,
            username = manager.state.value.username,
            policy = manager.state.value.policy,
            error = manager.state.value.storageError,
            biometricEnabled = manager.state.value.biometricEnabled
        )
    )

    init {
        viewModelScope.launch { manager.initialize() }
    }

    fun dismissFeedback() = clearInternalMessages()

    fun onBackground() {
        manager.onBackground()
        biometricJob?.cancel()
    }
    fun onForeground() = manager.onForeground()
    fun lockNow() = manager.lockNow()

    private fun execute(
        successMessage: String,
        work: suspend () -> Unit
    ): Job? {
        if (busy.value) return null
        busy.value = true
        clearInternalMessages()
        return viewModelScope.launch {
            try {
                work()
                message.value = successMessage
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error.value = failure.message ?: "تعذر تنفيذ إجراء الحماية"
            } finally {
                busy.value = false
            }
        }
    }

    private fun clearInternalMessages() {
        error.value = null
        message.value = null
    }

    fun unlock(username: String, password: String) =
        execute("تم فتح القفل") {
            manager.unlock(username, password)
        }

    fun activate(username: String, password: String, confirm: String, policy: LockPolicy) =
        execute("تم تفعيل حماية الدخول") {
            require(password == confirm) { "تأكيد كلمة المرور غير مطابق" }
            manager.activate(username, password, policy)
        }

    fun enableBiometric(activity: FragmentActivity, password: String) {
        biometricJob = execute("تم تفعيل فتح القفل بالبصمة") {
            manager.enableBiometric(password) { requestBiometric(activity, it) }
        } ?: biometricJob
    }

    fun unlockBiometric(activity: FragmentActivity) {
        biometricJob = execute("تم فتح القفل") {
            manager.unlockBiometric { requestBiometric(activity, it) }
        } ?: biometricJob
    }

    fun disableBiometric() {
        execute("تم إيقاف فتح القفل بالبصمة") { manager.disableBiometric() }
    }

    fun updateCredentials(
        oldPassword: String,
        username: String,
        password: String,
        confirm: String
    ) = execute("تم تحديث بيانات الدخول") {
        require(password == confirm) { "تأكيد كلمة المرور غير مطابق" }
        manager.changeCredentials(oldPassword, username, password)
    }

    fun updatePolicy(password: String, policy: LockPolicy) =
        execute(if (policy == LockPolicy.OFF) "تم إيقاف القفل" else "تم تحديث مدة القفل") {
            manager.changePolicy(password, policy)
        }
}