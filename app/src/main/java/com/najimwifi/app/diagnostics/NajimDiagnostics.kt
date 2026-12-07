package com.najimwifi.app.diagnostics

import android.util.Log
import com.najimwifi.app.BuildConfig
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Only intentionally emitted timings, never customer IDs, balances or credentials. */
object NajimDiagnostics {
    private const val TAG = "NajimPerf"
    private const val MAX_ROWS = 160
    private val rows = ArrayDeque<String>()
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val changes = MutableStateFlow(0L)
    val revision: StateFlow<Long> = changes

    private fun record(message: String, warning: Boolean = false) {
        if (!BuildConfig.DEBUG) return // Zero diagnostic retention and Logcat output in Release.
        val line = "${LocalTime.now().format(clock)}  ${message.take(180)}"
        synchronized(rows) {
            if (rows.size == MAX_ROWS) rows.removeFirst()
            rows.addLast(line)
            changes.value = changes.value + 1L
        }
        if (warning) Log.w(TAG, message) else Log.i(TAG, message)
    }

    /** One event per real upstream subscription, not per recomposition/frame. */
    fun homeObserverStarted(subscriptionNumber: Int) {
        record("بدء مراقبة بيانات الرئيسية (اشتراك $subscriptionNumber)")
    }

    fun navigationFrame(destination: String, durationMs: Long) {
        record("فتح $destination: ${durationMs}ms", warning = durationMs >= 200L)
    }

    fun databaseOpened(durationMs: Long) {
        record("فتح قاعدة البيانات المشفرة: ${durationMs}ms", warning = durationMs >= 1_000L)
    }

    fun databaseFailure(exceptionType: String) {
        // Exception types only; never print SQL text or a credential-bearing exception message.
        record("تعذر فتح قاعدة البيانات (${exceptionType.take(50)})", warning = true)
    }

    /** Record only finite, known state labels and numeric codes, never Google credentials. */
    fun driveAuthorization(stage: String, activityCode: Int? = null, googleCode: Int? = null) {
        val allowedStages = setOf("requested", "consent_opened", "authorized", "failed", "canceled")
        val safeStage = stage.takeIf { it in allowedStages } ?: "failed"
        val detail = buildString {
            append("تفويض Drive: ")
            append(safeStage)
            if (activityCode != null) append("، activityCode=").append(activityCode)
            if (googleCode != null) append("، googleCode=").append(googleCode)
        }
        record(detail, warning = safeStage == "failed" || safeStage == "canceled")
    }

    fun appLaunched() { record("بدء تشغيل التطبيق") }

    fun snapshot(): String = synchronized(rows) {
        if (rows.isEmpty()) "لا توجد أحداث مسجلة بعد. افتح بعض الشاشات ثم أعد عرض السجل."
        else rows.joinToString("\n")
    }
}
