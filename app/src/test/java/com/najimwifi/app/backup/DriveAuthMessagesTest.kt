package com.najimwifi.app.backup

import org.junit.Assert.assertTrue
import org.junit.Test

class DriveAuthMessagesTest {
    @Test fun developerConfigurationHasDistinctGuidance() {
        assertTrue(DriveAuthMessages.googleStatus(10).contains("SHA-1"))
    }

    @Test fun networkErrorHasDistinctGuidance() {
        assertTrue(DriveAuthMessages.googleStatus(7).contains("الإنترنت"))
    }

    @Test fun cancelDoesNotClaimUserExplicitlyDenied() {
        val label = DriveAuthMessages.activityCanceled()
        assertTrue(label.contains("دون موافقة مكتملة"))
        assertTrue(!label.contains("رفض المستخدم"))
    }

    @Test fun unknownCodeIsStillDiagnosable() {
        assertTrue(DriveAuthMessages.googleStatus(21999).contains("رمز الخطأ"))
    }
}
