package dev.projectmax.core;

import dev.projectmax.rules.Pacs008CbprRules;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ValidatorTest {

    private final Validator validator = Pacs008CbprRules.validator();

    @Test
    void reportsBrokenXml() {
        ValidationReport report = validator.validate("<Document><unclosed>".getBytes(StandardCharsets.UTF_8));

        assertFalse(report.isValid());
        assertEquals("PARSE-001", report.findings().get(0).ruleId());
    }

    @Test
    void stopsAtTheWrongMessageType() {
        String pacs009 = "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pacs.009.001.08\"><FICdtTrf/></Document>";

        ValidationReport report = validator.validate(pacs009.getBytes(StandardCharsets.UTF_8));

        assertEquals(1, report.findings().size());
        assertEquals("MSG-001", report.findings().get(0).ruleId());
        assertEquals("pacs.009.001.08", report.messageType());
    }

    @Test
    void refusesDoctypeDeclarations() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08\">&x;</Document>";

        ValidationReport report = validator.validate(xxe.getBytes(StandardCharsets.UTF_8));

        assertEquals("PARSE-001", report.findings().get(0).ruleId());
    }
}
