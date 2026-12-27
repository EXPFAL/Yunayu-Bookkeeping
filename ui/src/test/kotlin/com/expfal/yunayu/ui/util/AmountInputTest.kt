package com.expfal.yunayu.ui.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AmountInputTest {

    @Test
    fun `evaluates two operand expressions`() {
        assertEquals(2000L, resolvedAmountCents("12+8"))
        assertEquals(1650L, resolvedAmountCents("20-3.5"))
        assertEquals(1000L, resolvedAmountCents("12.5×0.8"))
        assertEquals(3333L, resolvedAmountCents("100÷3"))
        assertNull(resolvedAmountCents("5-10"))
        assertNull(resolvedAmountCents("3-5"))
        assertNull(resolvedAmountCents("10÷0"))
        assertNull(resolvedAmountCents("10×0"))
    }

    @Test
    fun `rejects overflow beyond integer digit limit`() {
        assertEquals("9999999+9", appendAmountDigit("9999999+", '9'))
        assertEquals("9999999", appendAmountDigit("9999999", '1'))
        assertNull(resolvedAmountCents("9999999+9999999"))
        assertNull(resolvedAmountCents("9999999×2"))
    }

    @Test
    fun `trailing operator replaces operator or chains evaluation`() {
        assertEquals(1200L, resolvedAmountCents("12+"))
        assertEquals(1200L, resolvedAmountCents("12×"))
        assertEquals("10.+", appendAmountOperator("10.", '+'))
        assertEquals("12+", appendAmountOperator("12", '+'))
        assertEquals("12×", appendAmountOperator("12+", '×'))
        assertEquals("20÷", appendAmountOperator("12+8", '÷'))
    }
}
