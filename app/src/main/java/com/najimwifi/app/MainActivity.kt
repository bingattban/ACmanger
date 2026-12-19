package com.najimwifi.app

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import android.os.Bundle
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.najimwifi.app.backup.LegacyEncryptionCutover
import com.najimwifi.app.diagnostics.NajimDiagnostics
import com.najimwifi.app.ui.icon.LauncherIconSwitcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private sealed interface Startup {
        data object Checking : Startup
        data object Ready : Startup
        data class Blocked(val explanation: String) : Startup
    }

    private var startup by mutableStateOf<Startup>(Startup.Checking)

    override fun onStart() {
        super.onStart()
        // Cancel any pending icon update if the user returns to the app.
        LauncherIconSwitcher.onAppVisible()
    }

    override fun onStop() {
        super.onStop()
        // Updating a launcher alias while the Activity is on screen may cause
        // the launcher/ROM to close it despite DONT_KILL_APP.
        // Do not treat screen rotations or other configuration changes as exits.
        if (!isChangingConfigurations) {
            LauncherIconSwitcher.onAppHidden(applicationContext)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NajimDiagnostics.appLaunched()
        // A normal launch must not wait for database migration checks or a
        // second Compose frame. Only a previously armed migration is gated.
        // Never open Room when the pending marker exists.
        val requiresRecovery = LegacyEncryptionCutover.hasScheduledCutover(applicationContext)
        startup = if (requiresRecovery) Startup.Checking else Startup.Ready
        setContent {
            LaunchedEffect(requiresRecovery) {
                if (!requiresRecovery) return@LaunchedEffect
                startup = try {
                    val outcome = withContext(Dispatchers.IO) {
                        val conversion = LegacyEncryptionCutover(applicationContext)
                        val result = conversion.performOnColdStart()
                        result to conversion.hasPendingRequest()
                    }
                    if (outcome.second) {
                        Startup.Blocked(
                            outcome.first.note ?: "التحويل لم يكتمل؛ أغلق التطبيق كاملًا وأعد فتحه"
                        )
                    } else {
                        outcome.first.note?.let {
                            val toast = Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG)
                            toast.show()
                            Handler(Looper.getMainLooper()).postDelayed({ toast.cancel() }, TRANSIENT_FEEDBACK_MILLIS)
                        }
                        Startup.Ready
                    }
                } catch (failure: Exception) {
                    Startup.Blocked(failure.message ?: "تعذر التحقق من حالة ترحيل البيانات")
                }
            }
            when (val result = startup) {
                Startup.Checking -> Column(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Text("التحقق من سلامة قاعدة البيانات…")
                }
                Startup.Ready -> NajimWifiApp()
                is Startup.Blocked -> Column(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("تم إيقاف فتح البيانات لحمايتها", style = MaterialTheme.typography.titleLarge)
                    Text(result.explanation)
                    Text("لا تحذف بيانات التطبيق. أعد تشغيله بعد معالجة سبب التوقف.")
                }
            }
        }
    }
}
