package com.putonaclinic.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumbersTest {
    @Test fun keepsInternationalNumbers() {
        assertEquals("+919876543210", PhoneNumbers.normalize("+91 98765-43210", "91"))
        assertEquals("+441234567890", PhoneNumbers.normalize("0044 1234 567890", "91"))
    }

    @Test fun addsDefaultCountryCodeToLocalNumbers() {
        assertEquals("+919876543210", PhoneNumbers.normalize("98765 43210", "91"))
        assertEquals("+919876543210", PhoneNumbers.normalize("098765 43210", "91"))
    }

    @Test fun rejectsJunk() {
        assertNull(PhoneNumbers.normalize("", "91"))
        assertNull(PhoneNumbers.normalize("123", "91"))
    }

    @Test fun waIdIsDigitsOnly() {
        assertEquals("919876543210", PhoneNumbers.waId("+919876543210"))
    }
}
