package com.najimwifi.app.ui.settings

import com.najimwifi.app.backup.DriveHttpException
import com.najimwifi.app.backup.DriveFailureReason
import com.najimwifi.app.backup.classifyDriveFailureReasons
import org.junit.Assert.assertEquals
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

    @Test fun recognizesOnlyKnownDriveFailureCategories() {
        assertEquals(DriveFailureReason.API_DISABLED, classifyDriveFailureReasons(listOf("accessNotConfigured")))
        assertEquals(DriveFailureReason.API_DISABLED, classifyDriveFailureReasons(listOf("SERVICE_DISABLED")))
        assertEquals(DriveFailureReason.SCOPE_INSUFFICIENT, classifyDriveFailureReasons(listOf("ACCESS_TOKEN_SCOPE_INSUFFICIENT")))
        assertEquals(DriveFailureReason.ACCOUNT_POLICY, classifyDriveFailureReasons(listOf("domainPolicy")))
        assertEquals(DriveFailureReason.QUOTA, classifyDriveFailureReasons(listOf("rateLimitExceeded")))
        assertEquals(DriveFailureReason.UNKNOWN, classifyDriveFailureReasons(listOf("private-unknown")))
        assertEquals(DriveFailureReason.UNKNOWN, classifyDriveFailureReasons(emptyList()))
    }

    @Test fun providesSpecificActionsFor403Categories() {
        assertTrue(driveVerificationFailure(DriveHttpException(403, DriveFailureReason.API_DISABLED)).contains("غير مفعّلة"))
        assertTrue(driveVerificationFailure(DriveHttpException(403, DriveFailureReason.SCOPE_INSUFFICIENT)).contains("أعد الربط"))
        assertTrue(driveVerificationFailure(DriveHttpException(403, DriveFailureReason.ACCOUNT_POLICY)).contains("حسابًا آخر"))
        assertTrue(driveVerificationFailure(DriveHttpException(403, DriveFailureReason.QUOTA)).contains("حد الاستخدام"))
    }

}
