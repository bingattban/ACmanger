package com.najimwifi.app.domain
import com.najimwifi.app.domain.model.adjustedBalance
import org.junit.Assert.assertEquals
import org.junit.Test

class ManualBalanceTest {
    @Test fun increaseAndDecrease() {
        assertEquals(110L, adjustedBalance(100, 10, 0))
        assertEquals(90L, adjustedBalance(100, 0, 10))
        assertEquals(0L, adjustedBalance(100, 0, 100))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsNegativeBalance() { adjustedBalance(5, 0, 6) }
    @Test(expected = IllegalArgumentException::class) fun rejectsBothDirections() { adjustedBalance(5, 2, 1) }
    @Test(expected = IllegalArgumentException::class) fun rejectsNoChange() { adjustedBalance(5, 0, 0) }
    @Test(expected = ArithmeticException::class) fun rejectsOverflow() { adjustedBalance(Long.MAX_VALUE, 1, 0) }
}
