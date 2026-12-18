package dev.projectmax.core;

import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Layer 1: checks the message against the official ISO 20022 XSD.
 *
 * <p>The XSD is not bundled yet. When the resource is missing, the check reports one
 * information finding and the other layers still run.
 */
public final class SchemaCheck {

    public static final String RULE_ID = "SCHEMA-001";
    private final Schema schema;
    private final String resource;

    private SchemaCheck(Schema schema, String resource) {
        this.schema = schema;
        this.resource = resource;
    }

    public static SchemaCheck fromClasspath(String resource) {
        URL url = SchemaCheck.class.getResource(resource);
        if (url == null) {
            return new SchemaCheck(null, resource);
        }
        try {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file,jar:file");
            return new SchemaCheck(factory.newSchema(url), resource);
        } catch (SAXException e) {
            throw new IllegalStateException("Could not load schema " + resource, e);
        }
    }

    public boolean isAvailable() {
        return schema != null;
    }

    public List<Finding> check(PaymentDocument document) {
        if (schema == null) {
            return List.of(new Finding("SCHEMA-000", Severity.INFO, "/",
                    "Schema check skipped: the XSD " + resource + " is not installed.",
                    "Add the official ISO 20022 XSD to src/main/resources" + resource + " to switch this check on."));
        }
        List<Finding> findings = new ArrayList<>();
        try {
            Validator validator = schema.newValidator();
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            validator.setErrorHandler(new Collector(findings));
            validator.validate(new StreamSource(new StringReader(serialize(document))));
        } catch (SAXException | IOException | TransformerException e) {
            findings.add(new Finding(RULE_ID, Severity.ERROR, "/", "Schema check stopped: " + e.getMessage(),
                    "Fix the first schema error and validate again."));
        }
        return findings;
    }

    private static String serialize(PaymentDocument document) throws TransformerException {
        TransformerFactory factory = TransformerFactory.newInstance();
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer transformer = factory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        StringWriter out = new StringWriter();
        transformer.transform(new DOMSource(document.root()), new StreamResult(out));
        return out.toString();
    }

    /** Turns the parser's technical messages into findings, dropping the cvc-* code prefix. */
    private record Collector(List<Finding> findings) implements ErrorHandler {
        @Override public void warning(SAXParseException e) { add(e, Severity.WARNING); }
        @Override public void error(SAXParseException e) { add(e, Severity.ERROR); }
        @Override public void fatalError(SAXParseException e) { add(e, Severity.ERROR); }

        private void add(SAXParseException e, Severity severity) {
            String text = e.getMessage() == null ? "Schema violation" : e.getMessage().replaceFirst("^cvc-[\\w.-]+: ", "");
            findings.add(new Finding(RULE_ID, severity, "line " + e.getLineNumber() + ", column " + e.getColumnNumber(),
                    text, "Check this element's name, order and format against the pacs.008.001.08 schema."));
        }
    }
}
