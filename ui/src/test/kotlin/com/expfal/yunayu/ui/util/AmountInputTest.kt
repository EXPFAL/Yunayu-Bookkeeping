package com.expfal.yunayu.ui.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AmountInputTest {

    @Test
    fun `evaluates two operand expressions`() {
        assertEquals(2000L, resolvedAmountCents("12+8"))
        assertEquals(1650L, resolvedAmountCents("20-3.5"))
        assertNull(resolvedAmountCents("5-10"))
        assertNull(resolvedAmountCents("3-5"))
    }

    @Test
    fun `rejects overflow beyond integer digit limit`() {
        assertEquals("9999999+9", appendAmountDigit("9999999+", '9'))
        assertEquals("9999999", appendAmountDigit("9999999", '1'))
        assertNull(resolvedAmountCents("9999999+9999999"))
    }

    @Test
    fun `trailing operator keeps left amount until right operand arrives`() {
        assertEquals(1200L, resolvedAmountCents("12+"))
        assertEquals("10.+", appendAmountOperator("10.", '+'))
        assertEquals("12+", appendAmountOperator("12", '+'))
    }
}
