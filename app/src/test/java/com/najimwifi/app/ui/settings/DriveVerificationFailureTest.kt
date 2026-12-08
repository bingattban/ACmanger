package com.najimwifi.app.ui.settings

import com.najimwifi.app.backup.DriveHttpException
import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class DriveVerificationFailureTest {
    @Test fun distinguishesAuthenticationAndServiceErrors() {
        assertTrue(driveVerificationFailure(DriveHttpException(401)).contains("أعد الربط"))
        assertTrue(driveVerificationFailure(DriveHttpException(403)).contains("تم التفويض"))
        assertTrue(driveVerificationFailure(DriveHttpException(429)).contains("الحد المسموح"))
        assertTrue(driveVerificationFailure(DriveHttpException(503)).contains("غير متاحة"))
    }

    @Test fun neverDisplaysRawExceptionDetails() {
        val marker = "private-test-marker"
        for (error in listOf(IOException(marker), IllegalStateException(marker))) {
            assertFalse(driveVerificationFailure(error).contains(marker))
        }
    }
}
