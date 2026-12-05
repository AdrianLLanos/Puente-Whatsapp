package com.example.puente_whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumberTest {
    @Test fun addsBoliviaOnlyForLocalMobileNumbers() {
        for ((input, expected) in mapOf(
            "70000000" to "59170000000",
            "60000000" to "59160000000",
            "  7000-0000  " to "59170000000",
            "(7000) 0000" to "59170000000"
        )) assertEquals(input, expected, PhoneNumber.normalize(input))
        for (input in listOf("20000000", "50000000", "80000000", "90000000")) {
            assertNull(input, PhoneNumber.normalize(input))
        }
    }

    @Test fun preservesExplicitCountryCodesAsDigitsForWhatsApp() {
        for ((input, expected) in mapOf(
            "+591 7000-0000" to "59170000000",
            "59170000000" to "59170000000",
            "0059170000000" to "59170000000",
            "tel:+59170000000" to "59170000000",
            "+591 2 1234567" to "59121234567",
            "+54 9 11 1234 5678" to "5491112345678",
            "0012025550123" to "12025550123"
        )) assertEquals(input, expected, PhoneNumber.normalize(input))
    }

    @Test fun rejectsMissingCountryShortNumbersAndMalformedBolivianNumbers() {
        for (input in listOf("", "110", "911", "+591", "+59112345678", "+591700000000",
            "5491112345678", "+0123456789", "+1234567890123456")) {
            assertNull(input, PhoneNumber.normalize(input))
        }
    }

    @Test fun rejectsCodesExtensionsAndTextInsteadOfExtractingDigits() {
        for (input in listOf("*123#", "70000000#", "70000000;123", "70000000,1",
            "Cliente 70000000", "70000000 71111111", "+59170000000?text=hola",
            "+59170000000;ext=2", "++59170000000", "7".repeat(257))) {
            assertNull(input, PhoneNumber.normalize(input))
        }
    }
}
