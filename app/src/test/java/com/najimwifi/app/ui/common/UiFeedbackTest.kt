package com.najimwifi.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class UiFeedbackTest {
    @Test fun transientFeedbackIsThreeSeconds() {
        assertEquals(3_000L, TRANSIENT_FEEDBACK_MILLIS)
    }
}
