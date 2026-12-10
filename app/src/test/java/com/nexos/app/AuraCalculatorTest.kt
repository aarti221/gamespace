package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AuraCalculatorTest {
    @Test fun precedenceIsCorrect() = assertEquals("14", AuraCalculator.evaluate("2+3*4"))
    @Test fun parenthesesAreCorrect() = assertEquals("20", AuraCalculator.evaluate("(2+3)*4"))
    @Test fun decimalsWork() = assertEquals("2.5", AuraCalculator.evaluate("10/4"))
    @Test fun invalidExpressionsFailSafely() = assertEquals("Error", AuraCalculator.evaluate("7/0"))
}
