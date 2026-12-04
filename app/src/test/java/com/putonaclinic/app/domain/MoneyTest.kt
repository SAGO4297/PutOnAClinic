package com.putonaclinic.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun parsesAmounts() {
        assertEquals(125050L, Money.parseToMinor("1,250.50"))
        assertEquals(50000L, Money.parseToMinor("500"))
        assertEquals(1L, Money.parseToMinor("0.005"))
        assertNull(Money.parseToMinor("abc"))
        assertNull(Money.parseToMinor("-5"))
    }

    @Test fun formatsAmounts() {
        assertEquals("₹1,250.50", Money.format(125050, "₹"))
        assertEquals("-₹10.00", Money.format(-1000, "₹"))
        assertEquals("12.5K", Money.compact(1_250_000))
    }
}
