package dev.projectmax.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IbanTest {

    @Test
    void acceptsPublishedExampleIbans() {
        assertTrue(Iban.isValid("GB82WEST12345698765432"));
        assertTrue(Iban.isValid("DE89370400440532013000"));
    }

    @Test
    void rejectsWrongCheckDigits() {
        assertFalse(Iban.isValid("DE89370400440532013001"));
        assertFalse(Iban.isValid("GB83WEST12345698765432"));
    }

    @Test
    void rejectsBadFormat() {
        assertFalse(Iban.hasValidFormat("gb82west12345698765432"));
        assertFalse(Iban.hasValidFormat("GB82 WEST 1234 5698 7654 32"));
        assertFalse(Iban.hasValidFormat(""));
        assertFalse(Iban.hasValidFormat(null));
    }
}
