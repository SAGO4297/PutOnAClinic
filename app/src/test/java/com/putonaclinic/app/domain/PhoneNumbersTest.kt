package com.putonaclinic.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test fun keepsInternationalNumbers() {
        assertEquals("+919876543210", PhoneNumbers.normalize("+91 98765-43210", "91"))
        assertEquals("+441234567890", PhoneNumbers.normalize("0044 1234 567890", "91"))
        assertEquals("+971501234567", PhoneNumbers.normalize("+971 50 123 4567", "91"))
        assertEquals("+4930123456", PhoneNumbers.normalize("+49 30 123456", "91"))
    }

    @Test fun addsDefaultCountryCodeToLocalNumbers() {
        assertEquals("+919876543210", PhoneNumbers.normalize("98765 43210", "91"))
        assertEquals("+919876543210", PhoneNumbers.normalize("098765 43210", "91"))
        // Local number that happens to start with 91 still gets the country code.
        assertEquals("+919123456789", PhoneNumbers.normalize("9123456789", "91"))
        // Country code typed without '+'.
        assertEquals("+919876543210", PhoneNumbers.normalize("919876543210", "91"))
    }

    /** Regression: an 11-digit typo used to become "+98…" (Iran) and open a stranger's WhatsApp. */
    @Test fun rejectsLocalNumbersWithWrongLength() {
        assertNull(PhoneNumbers.normalize("98765432101", "91"))
        assertNull(PhoneNumbers.normalize("987654321", "91"))
        assertNull(PhoneNumbers.normalize("+91 98765 4321", "91"))
    }

    @Test fun rejectsJunk() {
        assertNull(PhoneNumbers.normalize("", "91"))
        assertNull(PhoneNumbers.normalize("123", "91"))
        assertNull(PhoneNumbers.normalize("abc", "91"))
    }

    @Test fun validatesStoredNumbers() {
        assertTrue(PhoneNumbers.isValid("+919876543210"))
        assertFalse(PhoneNumbers.isValid("+9198765432101"))
        assertFalse(PhoneNumbers.isValid("98765"))
    }

    @Test fun waIdIsDigitsOnly() {
        assertEquals("919876543210", PhoneNumbers.waId("+919876543210"))
    }
}
