package com.najimwifi.app.ui

import com.najimwifi.app.ui.settings.BackupDialogRoute
import com.najimwifi.app.ui.settings.backupDialogRoute
import com.najimwifi.app.ui.settings.backupFailureMessage
import com.najimwifi.app.backup.DriveHttpException
import org.junit.Assert.*
import org.junit.Test

class BackupFeedbackTest {
    @Test fun resultTakesPriorityAndAcknowledgmentReturnsToRetry() {
        assertEquals(BackupDialogRoute.FEEDBACK, backupDialogRoute(true, false, true, false, false))
        assertEquals(BackupDialogRoute.LEGACY, backupDialogRoute(true, false, false, false, false))
        assertEquals(BackupDialogRoute.FEEDBACK, backupDialogRoute(false, true, true, false, false))
        assertEquals(BackupDialogRoute.PREVIEW, backupDialogRoute(false, true, false, false, false))
        assertEquals(BackupDialogRoute.PREVIEW, backupDialogRoute(false, true, false, true, false))
        assertEquals(BackupDialogRoute.NONE, backupDialogRoute(false, false, true, false, true))
        assertEquals(BackupDialogRoute.NONE, backupDialogRoute(false, false, false, false, false))
    }

    @Test fun commonErrorsExplainTheActualProblem() {
        assertTrue(backupFailureMessage(javax.crypto.AEADBadTagException()).contains("العبارة غير صحيحة"))
        assertTrue(backupFailureMessage(java.net.UnknownHostException()).contains("الإنترنت"))
        assertTrue(backupFailureMessage(java.net.SocketTimeoutException()).contains("مهلة"))
        assertTrue(backupFailureMessage(java.net.ConnectException()).contains("السيرفر"))
        assertTrue(backupFailureMessage(java.io.EOFException()).contains("تالف"))
        assertTrue(backupFailureMessage(DriveHttpException(401)).contains("أعد الاتصال"))
        assertTrue(backupFailureMessage(DriveHttpException(403)).contains("الصلاحيات"))
        assertTrue(backupFailureMessage(DriveHttpException(503)).contains("503"))
    }
}
