package dev.projectmax.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs the three layers in order: parse, schema check, then every rule.
 * A message of the wrong type stops after the type check, because the rules assume its structure.
 */
public final class Validator {

    private final String expectedNamespace;
    private final SchemaCheck schemaCheck;
    private final List<Rule> rules;

    public Validator(String expectedNamespace, SchemaCheck schemaCheck, List<Rule> rules) {
        this.expectedNamespace = expectedNamespace;
        this.schemaCheck = schemaCheck;
        this.rules = List.copyOf(rules);
    }

    public List<Rule> rules() {
        return rules;
    }

    public ValidationReport validate(byte[] xml) {
        PaymentDocument document;
        try {
            document = PaymentDocument.parse(xml);
        } catch (MessageParseException e) {
            return new ValidationReport("unknown", List.of(new Finding("PARSE-001", Severity.ERROR, "/",
                    "The file is not a readable ISO 20022 message: " + e.getMessage(),
                    "Fix the XML syntax (for example an unclosed tag or a stray character) and validate again.")));
        }

        if (!expectedNamespace.equals(document.namespace())) {
            return new ValidationReport(document.messageType(), List.of(Finding.error("MSG-001", document.root(),
                    "This is a " + document.messageType() + " message; this validator checks "
                            + expectedNamespace.substring(expectedNamespace.lastIndexOf(':') + 1) + ".",
                    "Send a pacs.008.001.08 message, or use a validator for this message type.")));
        }

        List<Finding> findings = new ArrayList<>(schemaCheck.check(document, xml));
        for (Rule rule : rules) {
            findings.addAll(rule.check(document));
        }
        return new ValidationReport(document.messageType(), findings);
    }
}
