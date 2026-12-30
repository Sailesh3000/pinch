package com.expensetracker.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersMoneyTest {

    @Test
    fun `rupees group in lakhs and crores`() {
        assertEquals("₹999.00", Formatters.money(999.0))
        assertEquals("₹1,240.50", Formatters.money(1240.5))
        assertEquals("₹6,55,205.00", Formatters.money(655205.0))
        assertEquals("₹1,23,45,678.90", Formatters.money(12345678.9))
    }

    @Test
    fun `other currencies group in thousands`() {
        assertEquals("$1,234,567.00", Formatters.money(1234567.0, "USD"))
    }

    @Test
    fun `whole amounts round and drop paise`() {
        assertEquals("₹1,813", Formatters.moneyWhole(1813.1))
        assertEquals("₹1,00,000", Formatters.moneyWhole(99999.5))
        assertEquals("-₹50.00", Formatters.moneySigned(-50.0))
    }
}
