package dev.projectmax.status;

import dev.projectmax.core.Rule;
import dev.projectmax.rules.Pacs008CbprRules;
import org.junit.jupiter.api.Test;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatusExplainerTest {

    private static final Path SAMPLES = Path.of("samples", "pacs002");

    private static StatusExplainer.Explanation explain(String file) throws Exception {
        return StatusExplainer.explain(Files.readAllBytes(SAMPLES.resolve(file)));
    }

    @Test
    void explainsARejection() throws Exception {
        StatusExplainer.Explanation e = explain("rejected-rr03.xml");

        assertNull(e.error());
        StatusExplainer.TransactionStatus t = e.transactions().get(0);
        assertEquals("RJCT", t.status());
        assertEquals("8a562c67-ca16-48ba-b074-65581be6f001", t.originalUetr());
        assertEquals("PMX-20261218-0001", t.originalMessageId());
        StatusExplainer.Reason reason = t.reasons().get(0);
        assertEquals("RR03", reason.code());
        assertEquals("Creditor town name missing", reason.additionalInfo());
        assertTrue(reason.explained().orElseThrow().preventedBy().contains("ADDR-002"));
    }

    @Test
    void explainsAnAcceptance() throws Exception {
        StatusExplainer.TransactionStatus t = explain("accepted-acsc.xml").transactions().get(0);

        assertEquals("ACSC", t.status());
        assertTrue(t.reasons().isEmpty());
    }

    @Test
    void refusesOtherMessageTypes() throws Exception {
        StatusExplainer.Explanation e = StatusExplainer.explain(
                Files.readAllBytes(Path.of("samples", "pacs008", "valid-basic.xml")));

        assertNotNull(e.error());
        assertTrue(e.error().contains("pacs.008"));
    }

    @Test
    void everyPreventingRuleExists() {
        Set<String> known = new HashSet<>(Set.of("SCHEMA-001", "PARSE-001"));
        for (Rule rule : Pacs008CbprRules.all()) {
            known.add(rule.id());
        }
        for (ReasonCodes.ReasonCode code : ReasonCodes.all()) {
            for (String rule : code.preventedBy()) {
                assertTrue(known.contains(rule), code.code() + " points at unknown rule " + rule);
            }
        }
    }

    @Test
    void samplesMatchTheOfficialSchema() throws Exception {
        Schema schema = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                .newSchema(new File("src/main/resources/xsd/pacs.002.001.10.xsd"));
        try (var files = Files.list(SAMPLES)) {
            for (Path sample : files.filter(p -> p.toString().endsWith(".xml")).toList()) {
                schema.newValidator().validate(new StreamSource(sample.toFile()));
            }
        }
    }
}
