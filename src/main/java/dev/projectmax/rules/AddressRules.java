package dev.projectmax.rules;

import dev.projectmax.core.Finding;
import dev.projectmax.core.PaymentDocument;
import dev.projectmax.core.Rule;
import org.w3c.dom.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Postal address rules for the move away from fully unstructured addresses. */
public final class AddressRules {

    static final String SOURCE = "CBPR+ structured address requirement (Swift / PMPG hybrid address guidance)";

    private static final Set<String> STRUCTURED = Set.of("Dept", "SubDept", "StrtNm", "BldgNb", "BldgNm", "Flr",
            "PstBx", "Room", "PstCd", "TwnNm", "TwnLctnNm", "DstrctNm", "CtrySubDvsn", "Ctry");
    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Map<String, String> PARTY_NAMES = Map.ofEntries(
            Map.entry("Dbtr", "Debtor"), Map.entry("Cdtr", "Creditor"),
            Map.entry("UltmtDbtr", "Ultimate debtor"), Map.entry("UltmtCdtr", "Ultimate creditor"),
            Map.entry("InitgPty", "Initiating party"), Map.entry("DbtrAgt", "Debtor agent"),
            Map.entry("CdtrAgt", "Creditor agent"), Map.entry("InstgAgt", "Instructing agent"),
            Map.entry("InstdAgt", "Instructed agent"), Map.entry("IntrmyAgt1", "Intermediary agent 1"),
            Map.entry("IntrmyAgt2", "Intermediary agent 2"), Map.entry("IntrmyAgt3", "Intermediary agent 3"));

    private AddressRules() {
    }

    public static Rule fullyUnstructured() {
        return Rule.of("ADDR-001", "Postal address must not be fully unstructured (address lines only)", SOURCE, doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element address : doc.descendants("PstlAdr")) {
                List<String> lines = addressLines(address);
                if (structuredFields(address).isEmpty() && !lines.isEmpty()) {
                    out.add(Finding.error("ADDR-001", address,
                            party(address) + " address uses address lines only (\"" + String.join(" | ", lines)
                                    + "\"). Fully unstructured addresses are being retired from CBPR+.",
                            "Put the town in TwnNm and the two-letter country code in Ctry. Keep any remaining detail"
                                    + " in at most two AdrLine elements (hybrid format), or use street, building number"
                                    + " and postcode fields (fully structured)."));
                }
            }
            return out;
        });
    }

    public static Rule townAndCountry() {
        return Rule.of("ADDR-002", "A structured or hybrid address must include town name and country", SOURCE, doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element address : doc.descendants("PstlAdr")) {
                Set<String> fields = structuredFields(address);
                if (fields.isEmpty()) {
                    continue;
                }
                List<String> missing = new ArrayList<>();
                if (!fields.contains("TwnNm")) {
                    missing.add("town name (TwnNm)");
                }
                if (!fields.contains("Ctry")) {
                    missing.add("country (Ctry)");
                }
                if (!missing.isEmpty()) {
                    out.add(Finding.error("ADDR-002", address,
                            party(address) + " address is missing " + String.join(" and ", missing) + ".",
                            "Add the missing field. If the town or country is inside an address line, move it into"
                                    + " its own field."));
                }
            }
            return out;
        });
    }

    public static Rule hybridLineLimit() {
        return Rule.of("ADDR-003", "A hybrid address may carry at most two address lines", SOURCE, doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element address : doc.descendants("PstlAdr")) {
                List<String> lines = addressLines(address);
                if (!structuredFields(address).isEmpty() && lines.size() > 2) {
                    out.add(Finding.error("ADDR-003", address,
                            party(address) + " address mixes structured fields with " + lines.size()
                                    + " address lines; a hybrid address allows at most two.",
                            "Move details such as street, postcode or building into their own fields and keep at most"
                                    + " two AdrLine elements."));
                }
            }
            return out;
        });
    }

    public static Rule countryCode() {
        return Rule.of("CTRY-001", "Country codes must be valid ISO 3166 two-letter codes", "ISO 3166-1 alpha-2", doc -> {
            List<Finding> out = new ArrayList<>();
            List<Element> countries = new ArrayList<>(doc.descendants("Ctry"));
            countries.addAll(doc.descendants("CtryOfRes"));
            for (Element country : countries) {
                String code = country.getTextContent() == null ? "" : country.getTextContent().trim();
                if (!COUNTRIES.contains(code)) {
                    String fix = "UK".equals(code)
                            ? "Use GB, the ISO code for the United Kingdom. UK is not an ISO 3166 code."
                            : "Use the two-letter ISO 3166 country code, for example GB, DE or IN.";
                    out.add(Finding.error("CTRY-001", country, "\"" + code + "\" is not a valid ISO country code.", fix));
                }
            }
            return out;
        });
    }

    private static Set<String> structuredFields(Element address) {
        return PaymentDocument.childElements(address).stream()
                .map(PaymentDocument::localName)
                .filter(STRUCTURED::contains)
                .collect(Collectors.toSet());
    }

    private static List<String> addressLines(Element address) {
        return PaymentDocument.children(address, "AdrLine").stream()
                .map(e -> e.getTextContent() == null ? "" : e.getTextContent().trim())
                .toList();
    }

    /** "Creditor", "Debtor agent" and so on, from the element that owns the address. */
    private static String party(Element address) {
        org.w3c.dom.Node parent = address.getParentNode();
        if (parent instanceof Element owner && "FinInstnId".equals(PaymentDocument.localName(owner))) {
            parent = owner.getParentNode();
        }
        String name = parent instanceof Element e ? PaymentDocument.localName(e) : "";
        return PARTY_NAMES.getOrDefault(name, name.isEmpty() ? "This" : name);
    }
}
