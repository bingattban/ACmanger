package com.najimwifi.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.ui.settings.BackupFeedbackDialog
import com.najimwifi.app.ui.theme.NajimWifiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupFeedbackInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun successAndFailureRemainUntilAcknowledged() {
        val message = mutableStateOf<String?>("تم تصدير النسخة الاحتياطية بنجاح")
        val failed = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme {
                    message.value?.let {
                        BackupFeedbackDialog(it, failed.value) { message.value = null }
                    }
                }
            }
        }
        compose.onNodeWithText("نتيجة العملية").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(10_000)
        compose.onNodeWithText("تم تصدير النسخة الاحتياطية بنجاح").assertIsDisplayed()
        compose.onNodeWithText("حسنًا").performClick()
        compose.onNodeWithText("نتيجة العملية").assertDoesNotExist()

        compose.runOnIdle {
            failed.value = true
            message.value = "تعذر الاتصال بالسيرفر. أعد المحاولة."
        }
        compose.onNodeWithText("فشلت العملية").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(10_000)
        compose.onNodeWithText("تعذر الاتصال بالسيرفر. أعد المحاولة.").assertIsDisplayed()
        compose.onNodeWithText("حسنًا").performClick()
        compose.onNodeWithText("فشلت العملية").assertDoesNotExist()
    }
}
