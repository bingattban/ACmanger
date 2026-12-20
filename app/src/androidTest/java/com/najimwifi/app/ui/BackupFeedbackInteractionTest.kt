package com.najimwifi.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.ui.settings.BackupFeedbackDialog
import com.najimwifi.app.ui.settings.DriveConnectionStatusCard
import com.najimwifi.app.ui.settings.DriveConnectionSession
import com.najimwifi.app.backup.DriveHttpException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import com.najimwifi.app.ui.theme.NajimWifiTheme
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.najimwifi.app.backup.DriveAuthorization
import com.najimwifi.app.backup.DriveFailureReason
import com.najimwifi.app.backup.parseDriveFailureReason
import org.junit.Assert.assertEquals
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

    @Test fun driveStatusDistinguishesConsentFromVerifiedAccess() {
        val stage = mutableStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme {
                    DriveConnectionStatusCard(
                        authorizing = stage.value in 1..2,
                        verifying = stage.value == 2,
                        verified = stage.value in listOf(3, 5),
                        hasFailure = stage.value == 4,
                        versionCount = if (stage.value == 5) 0 else null
                    )
                }
            }
        }
        compose.onNodeWithText("لم يُتحقق من الاتصال في هذه الجلسة").assertIsDisplayed()
        compose.runOnIdle { stage.value = 1 }
        compose.onNodeWithText("بانتظار اكتمال تفويض Google").assertIsDisplayed()
        compose.runOnIdle { stage.value = 2 }
        compose.onNodeWithText("جارٍ التحقق من الوصول إلى مجلد النسخ").assertIsDisplayed()
        compose.onNodeWithText("تم التحقق من الاتصال بـ Google Drive").assertDoesNotExist()
        compose.runOnIdle { stage.value = 4 }
        compose.onNodeWithText("لم يتم تأكيد الاتصال").assertIsDisplayed()
        compose.onNodeWithText("عدد النسخ المتاحة: 0").assertDoesNotExist()
        compose.runOnIdle { stage.value = 3 }
        compose.onNodeWithText("تم التحقق من الاتصال بـ Google Drive").assertIsDisplayed()
        compose.onNodeWithText("عدد النسخ المتاحة: 0").assertDoesNotExist()
        compose.onNodeWithText("يمكنك عرض النسخ أو استعادتها عند الحاجة.").assertIsDisplayed()
        compose.runOnIdle { stage.value = 5 }
        compose.onNodeWithText("عدد النسخ المتاحة: 0").assertIsDisplayed()
    }


    @Test fun savedAccountConnectsSilentlyOnlyAfterVerifiedAccess() = runBlocking {
        val session = DriveConnectionSession(null)
        var requests = 0
        val authorize: suspend (String) -> String = {
            assertEquals("saved@example.invalid", it)
            requests++
            "test-token"
        }
        val verify: suspend (String) -> Unit = {
            assertEquals("test-token", it)
            assertNull(session.token.value)
        }
        session.connectSilently(authorize, verify) { "consent required" }
        assertEquals(0, requests)
        session.selectedAccount.value = "saved@example.invalid"
        session.connectSilently(authorize, { throw DriveHttpException(503) }) { "consent required" }
        assertNull(session.token.value)
        assertFalse(session.checking.value)
        session.connectSilently({ throw IllegalArgumentException("AUTH_REQUIRED") }, verify) { "consent required" }
        assertEquals("consent required", session.authIssue.value)
        assertNull(session.token.value)
        session.connectSilently(authorize, verify) { "consent required" }
        assertEquals("test-token", session.token.value)
        assertNull(session.authIssue.value)
        assertFalse(session.checking.value)
        session.connectSilently(authorize, verify) { "consent required" }
        assertEquals(2, requests)
        session.manualAuthorizing.value = true
        session.connectSilently(authorize, verify, refresh = true) { "consent required" }
        assertEquals(2, requests)
        session.manualAuthorizing.value = false
        session.connectSilently(authorize, verify, refresh = true) { "consent required" }
        assertEquals(3, requests)
        assertEquals("test-token", session.token.value)
    }

    @Test fun driveAuthorizationUsesExplicitAccountAndOriginalScope() {
        val auth = DriveAuthorization(ApplicationProvider.getApplicationContext<Context>())
        val first = auth.request("first@example.invalid")
        val second = auth.request("second@example.invalid")
        assertEquals("first@example.invalid", first.account?.name)
        assertEquals("second@example.invalid", second.account?.name)
        assertEquals("com.google", second.account?.type)
        assertEquals(listOf(DriveAuthorization.APPDATA_SCOPE), second.requestedScopes.map { it.scopeUri })
    }

    @Test fun driveErrorPayloadUsesOnlyKnownReasons() {
        assertEquals(DriveFailureReason.API_DISABLED, parseDriveFailureReason(
            """{"error":{"errors":[{"reason":"accessNotConfigured"}],"message":"private-project-id"}}"""
        ))
        assertEquals(DriveFailureReason.SCOPE_INSUFFICIENT, parseDriveFailureReason(
            """{"error":{"details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}"""
        ))
        assertEquals(DriveFailureReason.UNKNOWN, parseDriveFailureReason(
            """{"error":{"message":"SERVICE_DISABLED","details":[{"reason":"private-unknown"}]}}"""
        ))
        assertEquals(DriveFailureReason.UNKNOWN, parseDriveFailureReason("not-json"))
    }

}
