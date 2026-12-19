package dev.projectmax.core;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A parsed ISO 20022 message with small helpers for finding elements by their local names.
 *
 * <p>Accepts either a bare {@code Document} root or a business message envelope that contains
 * an application header and a {@code Document} element. Paths are written as local names
 * separated by slashes, relative to the {@code Document} element, for example
 * {@code FIToFICstmrCdtTrf/GrpHdr/NbOfTxs}.
 */
public final class PaymentDocument {

    private final Element root;

    private PaymentDocument(Element root) {
        this.root = root;
    }

    public static PaymentDocument parse(byte[] xml) throws MessageParseException {
        try {
            DocumentBuilder builder = secureFactory().newDocumentBuilder();
            builder.setErrorHandler(null);
            Document dom = builder.parse(new ByteArrayInputStream(xml));
            Element top = dom.getDocumentElement();
            Element documentElement = "Document".equals(localName(top)) ? top : findFirst(top, "Document");
            if (documentElement == null) {
                throw new MessageParseException("No ISO 20022 Document element found", null);
            }
            return new PaymentDocument(documentElement);
        } catch (SAXException | IOException e) {
            throw new MessageParseException(e.getMessage(), e);
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("XML parser could not be configured", e);
        }
    }

    /** True when the Document element is the file's root, with no envelope around it. */
    public boolean isWholeFile() {
        return root == root.getOwnerDocument().getDocumentElement();
    }

    /** The ISO 20022 Document element. */
    public Element root() {
        return root;
    }

    /** The message namespace, for example urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08. */
    public String namespace() {
        String ns = root.getNamespaceURI();
        return ns == null ? "" : ns;
    }

    /** The short message identifier taken from the namespace, for example pacs.008.001.08. */
    public String messageType() {
        String ns = namespace();
        int idx = ns.lastIndexOf(':');
        return ns.isEmpty() ? "unknown" : ns.substring(idx + 1);
    }

    /** All elements matching a slash-separated path of local names, starting below the Document element. */
    public List<Element> find(String path) {
        return children(root, path);
    }

    public Optional<Element> first(String path) {
        List<Element> found = find(path);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    /** Every element anywhere in the message with the given local name, in document order. */
    public List<Element> descendants(String localName) {
        List<Element> out = new ArrayList<>();
        collect(root, localName, out);
        return out;
    }

    /** Every element anywhere in the message that carries the given attribute. */
    public List<Element> withAttribute(String attribute) {
        List<Element> out = new ArrayList<>();
        collectWithAttribute(root, attribute, out);
        return out;
    }

    public static List<Element> children(Element start, String path) {
        List<Element> current = List.of(start);
        for (String segment : path.split("/")) {
            List<Element> next = new ArrayList<>();
            for (Element element : current) {
                for (Element child : childElements(element)) {
                    if (segment.equals(localName(child))) {
                        next.add(child);
                    }
                }
            }
            current = next;
        }
        return current;
    }

    public static Optional<Element> child(Element start, String path) {
        List<Element> found = children(start, path);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    /** Trimmed text of the first element at the path, if present and not blank. */
    public static Optional<String> text(Element start, String path) {
        return child(start, path)
                .map(e -> e.getTextContent() == null ? "" : e.getTextContent().trim())
                .filter(s -> !s.isEmpty());
    }

    public static List<Element> childElements(Element element) {
        List<Element> out = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element child) {
                out.add(child);
            }
        }
        return out;
    }

    public static String localName(Node node) {
        String local = node.getLocalName();
        return local != null ? local : node.getNodeName();
    }

    /** XPath-style location such as /Document/FIToFICstmrCdtTrf/CdtTrfTxInf[1]/Cdtr/PstlAdr. */
    public static String pathOf(Element element) {
        if (element == null) {
            return "/";
        }
        List<String> parts = new ArrayList<>();
        Node node = element;
        while (node instanceof Element current) {
            String name = localName(current);
            int position = 1;
            int sameName = 0;
            Node parent = current.getParentNode();
            if (parent instanceof Element parentElement) {
                for (Element sibling : childElements(parentElement)) {
                    if (name.equals(localName(sibling))) {
                        sameName++;
                        if (sibling == current) {
                            position = sameName;
                        }
                    }
                }
            }
            boolean repeatable = name.equals("CdtTrfTxInf") || name.equals("AdrLine") || sameName > 1;
            parts.add(0, repeatable ? name + "[" + position + "]" : name);
            if ("Document".equals(name)) {
                break;
            }
            node = parent;
        }
        return "/" + String.join("/", parts);
    }

    private static void collect(Element element, String localName, List<Element> out) {
        for (Element child : childElements(element)) {
            if (localName.equals(localName(child))) {
                out.add(child);
            }
            collect(child, localName, out);
        }
    }

    private static void collectWithAttribute(Element element, String attribute, List<Element> out) {
        for (Element child : childElements(element)) {
            if (child.hasAttribute(attribute)) {
                out.add(child);
            }
            collectWithAttribute(child, attribute, out);
        }
    }

    private static Element findFirst(Element element, String localName) {
        for (Element child : childElements(element)) {
            if (localName.equals(localName(child))) {
                return child;
            }
            Element deeper = findFirst(child, localName);
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    /** A namespace-aware parser with DTDs and external entities switched off. */
    private static DocumentBuilderFactory secureFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory;
    }
}
