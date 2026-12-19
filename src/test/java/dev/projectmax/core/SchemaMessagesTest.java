package dev.projectmax.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaMessagesTest {

    @Test
    void explainsAPatternError() {
        SchemaMessages.Explained e = SchemaMessages.explain("cvc-pattern-valid: Value 'BBBB DEFF' is not facet-valid with"
                + " respect to pattern '[A-Z0-9]{4,4}[A-Z]{2,2}[A-Z0-9]{2,2}([A-Z0-9]{3,3}){0,1}' for type 'BICFIDec2014Identifier'.");

        assertTrue(e.message().startsWith("'BBBB DEFF' is not in the required format: this field must be a BIC"),
                e.message());
    }

    @Test
    void explainsAnElementInTheWrongPlace() {
        SchemaMessages.Explained e = SchemaMessages.explain("cvc-complex-type.2.4.a: Invalid content was found starting with"
                + " element '{\"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08\":ChrgBr}'. One of"
                + " '{\"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08\":PmtTpInf,"
                + " \"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08\":IntrBkSttlmAmt}' is expected.");

        assertEquals("Element ChrgBr is not allowed at this position. Expected next: PmtTpInf or IntrBkSttlmAmt.",
                e.message());
    }

    @Test
    void explainsAMaximumLength() {
        SchemaMessages.Explained e = SchemaMessages.explain("cvc-maxLength-valid: Value 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'"
                + " with length = '36' is not facet-valid with respect to maxLength '35' for type 'Max35Text'.");

        assertEquals("'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789' is 36 characters long; the maximum here is 35.", e.message());
    }

    @Test
    void keepsUnknownMessagesReadable() {
        SchemaMessages.Explained e = SchemaMessages.explain("cvc-something-new: Odd problem.");

        assertEquals("Odd problem.", e.message());
    }
}
