package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Test

class Beta13AuraTest {
    @Test fun calculator_precedence_and_parentheses() {
        assertEquals("14", AuraCalculatorEngine.evaluate("2+3*4"))
        assertEquals("20", AuraCalculatorEngine.evaluate("(2+3)*4"))
    }

    @Test fun calculator_rejects_invalid_and_division_by_zero() {
        assertEquals("Error", AuraCalculatorEngine.evaluate("1/0"))
        assertEquals("Error", AuraCalculatorEngine.evaluate("2+evil"))
    }

    @Test fun window_position_is_clamped_to_display() {
        assertEquals(0 to 0, AuraWindowMath.clampPosition(-20, -5, 300, 200, 1000, 700))
        assertEquals(700 to 500, AuraWindowMath.clampPosition(900, 800, 300, 200, 1000, 700))
    }

    @Test fun timer_elapsed_never_goes_negative() {
        assertEquals(0L, AuraWindowMath.elapsed(2000L, 1000L))
        assertEquals(5000L, AuraWindowMath.elapsed(1000L, 6000L))
        assertEquals("01:05", AuraWindowMath.formatTimer(65000L))
    }
}
