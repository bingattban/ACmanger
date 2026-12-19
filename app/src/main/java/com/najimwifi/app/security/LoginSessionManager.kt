package com.najimwifi.app.security

import android.content.Context
import android.os.SystemClock
import java.security.Signature
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Fail-closed local lock; it never accesses the Internet. */
data class SessionSnapshot(
    val configured: Boolean,
    val locked: Boolean,
    val username: String = "",
    val policy: LockPolicy = LockPolicy.OFF,
    val storageError: String? = null,
    val ready: Boolean = true,
    val biometricEnabled: Boolean = false
)

class LoginSessionManager internal constructor(context: Context, private val biometrics: BiometricAuthorization) {
    constructor(context: Context) : this(context, KeystoreBiometricAuthorization())

    @Volatile private var securityEpoch = 0L
    @Volatile private var foreground = false
    private val store = CredentialStore(context)
    private val mutex = Mutex()
    private var storageError: String? = null
    // Keystore access may block for hundreds of milliseconds on slower devices.
    // Start locked until the encrypted credential is loaded from Dispatchers.IO.
    private var credential: LocalCredential? = null
    private val current = MutableStateFlow(
        SessionSnapshot(configured = true, locked = true, ready = false)
    )
    val state: StateFlow<SessionSnapshot> = current
    private var leftAtElapsedRealtime: Long? = null

    /** Called once by the ViewModel; no UI or protected data is exposed until ready. */
    suspend fun initialize() = mutex.withLock {
        if (current.value.ready) return@withLock
        val loaded = try {
            withContext(Dispatchers.IO) { store.read() }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            storageError = "تعذر قراءة بيانات القفل. لا يمكن فتح التطبيق دون استعادة حماية الجهاز الأصلية."
            null
        }
        credential = loaded
        current.value = SessionSnapshot(
            configured = loaded != null || storageError != null,
            locked = storageError != null || loaded?.policy?.isEnabled == true,
            username = loaded?.username.orEmpty(),
            policy = loaded?.policy ?: LockPolicy.OFF,
            storageError = storageError,
            ready = true,
            biometricEnabled = loaded?.let { it.biometricAlias != null && it.policy.isEnabled } == true
        )
    }

    fun onBackground() {
        foreground = false
        securityEpoch++
        val policy = current.value.policy
        if (!current.value.configured || !policy.isEnabled) return
        leftAtElapsedRealtime = SystemClock.elapsedRealtime()
        if (policy == LockPolicy.IMMEDIATE) {
            current.value = current.value.copy(locked = true)
        }
    }

    fun onForeground() {
        foreground = true
        val since = leftAtElapsedRealtime ?: return
        leftAtElapsedRealtime = null
        val duration = current.value.policy.timeoutMillis ?: return
        val elapsed = SystemClock.elapsedRealtime() - since
        if (elapsed < 0L || elapsed >= duration) {
            current.value = current.value.copy(locked = true)
        }
    }

    fun lockNow() {
        securityEpoch++
        if (current.value.policy.isEnabled) {
            current.value = current.value.copy(locked = true)
        }
    }

    suspend fun activate(
        username: String,
        password: String,
        policy: LockPolicy
    ) = mutex.withLock {
        withContext(Dispatchers.Default) {
            require(current.value.ready && credential == null && storageError == null) {
                "القفل مفعّل مسبقًا أو تعذرت قراءة بياناته"
            }
            require(policy.isEnabled) { "اختر مدة القفل" }
            val name = checkedUsername(username)
            val next = LocalCredential(name, PasswordHasher.create(password), policy)
            store.write(next)
            credential = next
            current.value = SessionSnapshot(true, false, name, policy)
        }
    }

    suspend fun unlock(username: String, password: String) = mutex.withLock {
        withContext(Dispatchers.Default) {
            val record = requiredCredential()
            val verified = checkPassword(record, password, username.trim())
            credential = verified
            leftAtElapsedRealtime = null
            current.value = SessionSnapshot(true, false, verified.username, verified.policy, biometricEnabled = verified.biometricAlias != null && verified.policy.isEnabled)
        }
    }

    suspend fun changePolicy(password: String, policy: LockPolicy): Unit = mutex.withLock {
        withContext(Dispatchers.Default) {
            require(!current.value.locked) { "افتح القفل أولًا" }
            val verified = checkPassword(requiredCredential(), password)
            val next = verified.copy(policy = policy, biometricAlias = verified.biometricAlias.takeIf { policy.isEnabled })
            store.write(next)
            credential = next
            current.value = SessionSnapshot(true, false, next.username, policy, biometricEnabled = next.biometricAlias != null)
            if (!policy.isEnabled) verified.biometricAlias?.let { biometrics.delete(it) }
            Unit
        }
    }

    suspend fun changeCredentials(
        oldPassword: String,
        username: String,
        newPassword: String
    ): Unit = mutex.withLock {
        withContext(Dispatchers.Default) {
            require(!current.value.locked) { "افتح القفل أولًا" }
            val verified = checkPassword(requiredCredential(), oldPassword)
            val next = verified.copy(
                username = checkedUsername(username),
                password = PasswordHasher.create(newPassword),
                biometricAlias = null
            )
            store.write(next)
            credential = next
            current.value = SessionSnapshot(true, false, next.username, next.policy)
            verified.biometricAlias?.let { biometrics.delete(it) }
            Unit
        }
    }

    /** The alias is committed only after password verification AND a cryptographic prompt. */
    internal suspend fun enableBiometric(password: String, prompt: suspend (Signature) -> Signature): Unit = mutex.withLock {
        require(foreground && !current.value.locked && current.value.policy.isEnabled)
        val epoch = securityEpoch
        val verified = withContext(Dispatchers.Default) { checkPassword(requiredCredential(), password) }
        credential = verified
        val alias = "najim_biometric_" + UUID.randomUUID()
        var committed = false
        try {
            biometrics.create(alias)
            check(biometrics.prove(alias, prompt)) { "تعذر التحقق من البصمة" }
            check(foreground && epoch == securityEpoch && !current.value.locked) { "أعد المحاولة بعد فتح القفل" }
            val next = verified.copy(biometricAlias = alias)
            withContext(NonCancellable) {
                withContext(Dispatchers.IO) { store.write(next) }
                credential = next
                committed = true
                current.value = current.value.copy(biometricEnabled = true)
                verified.biometricAlias?.let { biometrics.delete(it) }
            }
        } finally {
            if (!committed) withContext(NonCancellable) { biometrics.delete(alias) }
        }
    }

    internal suspend fun disableBiometric(): Unit = mutex.withLock {
        require(!current.value.locked)
        val record = requiredCredential()
        val next = record.copy(biometricAlias = null)
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { store.write(next) }
            credential = next
            current.value = current.value.copy(biometricEnabled = false)
            record.biometricAlias?.let { biometrics.delete(it) }
        }
    }

    internal suspend fun unlockBiometric(prompt: suspend (Signature) -> Signature): Unit = mutex.withLock {
        val record = requiredCredential()
        require(foreground && current.value.locked && record.policy.isEnabled)
        val alias = requireNotNull(record.biometricAlias) { "البصمة غير مفعلة" }
        require(System.currentTimeMillis() >= record.blockedUntilEpochMillis) { "محاولات كثيرة؛ أعد المحاولة لاحقًا" }
        val epoch = securityEpoch
        check(biometrics.prove(alias, prompt)) { "تعذر التحقق من البصمة" }
        check(foreground && epoch == securityEpoch && current.value.locked) { "أعد المحاولة" }
        leftAtElapsedRealtime = null
        current.value = current.value.copy(locked = false)
    }

    private fun checkedUsername(value: String): String = value.trim().also {
        require(it.length in 3..64 && it.none(Char::isISOControl)) {
            "اسم المستخدم يجب أن يكون من 3 إلى 64 حرفًا"
        }
    }

    private fun requiredCredential(): LocalCredential {
        check(current.value.ready) { "يجري التحقق من بيانات الحماية" }
        return credential ?: error(storageError ?: "لم يتم إعداد القفل")
    }

    private fun checkPassword(
        currentRecord: LocalCredential,
        password: String,
        username: String? = null
    ): LocalCredential {
        val now = System.currentTimeMillis()
        if (now < currentRecord.blockedUntilEpochMillis) {
            val seconds = (currentRecord.blockedUntilEpochMillis - now + 999L) / 1000L
            throw IllegalArgumentException("محاولات كثيرة. أعد المحاولة بعد $seconds ثانية")
        }
        // Always run the KDF even when the supplied username is incorrect.
        val passwordMatches = PasswordHasher.matches(password, currentRecord.password)
        if (!passwordMatches || (username != null && username != currentRecord.username)) {
            val failures = (currentRecord.failures + 1).coerceAtMost(100)
            val step = (failures - 5).coerceAtLeast(0).coerceAtMost(5)
            val wait = if (failures >= 5) (30_000L shl step).coerceAtMost(900_000L) else 0L
            val blockedUntil = if (wait > 0L) Math.addExact(now, wait) else 0L
            val failed = currentRecord.copy(
                failures = failures,
                blockedUntilEpochMillis = blockedUntil
            )
            store.write(failed)
            credential = failed
            throw IllegalArgumentException(
                if (wait > 0L) "محاولات كثيرة. أعد المحاولة بعد ${wait / 1000L} ثانية"
                else "اسم المستخدم أو كلمة المرور غير صحيحين"
            )
        }
        return currentRecord.copy(failures = 0, blockedUntilEpochMillis = 0L).also {
            if (currentRecord.failures != 0 || currentRecord.blockedUntilEpochMillis != 0L) {
                store.write(it)
            }
        }
    }
}