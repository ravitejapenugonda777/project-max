package dev.projectmax.core;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the XML parser's schema error messages (cvc-* codes) into plain English with a fix.
 * Unknown messages fall back to the parser's text with the namespace noise removed.
 */
public final class SchemaMessages {

    /** A plain-English message and the fix to show with it. */
    public record Explained(String message, String fix) {
    }

    private static final Pattern PATTERN = Pattern.compile(
            "cvc-pattern-valid: Value '(.*)' is not facet-valid with respect to pattern '.*' for type '(\\w+)'\\.?");
    private static final Pattern WRONG_PLACE = Pattern.compile(
            "cvc-complex-type\\.2\\.4\\.a: Invalid content was found starting with element '(.+?)'\\. One of '(.+)' is expected\\.?");
    private static final Pattern NOT_ALLOWED = Pattern.compile(
            "cvc-complex-type\\.2\\.4\\.d: Invalid content was found starting with element '(.+?)'\\. No child element is expected at this point\\.?");
    private static final Pattern INCOMPLETE = Pattern.compile(
            "cvc-complex-type\\.2\\.4\\.b: The content of element '(.+?)' is not complete\\. One of '(.+)' is expected\\.?");
    private static final Pattern MAX_LENGTH = Pattern.compile(
            "cvc-maxLength-valid: Value '(.*)' with length = '(\\d+)' is not facet-valid with respect to maxLength '(\\d+)'.*");
    private static final Pattern MIN_LENGTH = Pattern.compile(
            "cvc-minLength-valid: Value '(.*)' with length = '(\\d+)' is not facet-valid with respect to minLength '(\\d+)'.*");
    private static final Pattern ENUMERATION = Pattern.compile(
            "cvc-enumeration-valid: Value '(.*)' is not facet-valid with respect to enumeration '\\[(.*)\\]'.*");
    private static final Pattern DATATYPE = Pattern.compile(
            "cvc-datatype-valid\\.1\\.2\\.1: '(.*)' is not a valid value for '(\\w+)'\\.?");
    private static final Pattern FRACTION = Pattern.compile(
            "cvc-fractionDigits-valid: Value '(.*)' has (\\d+) fraction digits, but the number of fraction digits has been limited to (\\d+)\\.?");
    private static final Pattern TOTAL_DIGITS = Pattern.compile(
            "cvc-totalDigits-valid: Value '(.*)' has (\\d+) total digits, but the number of total digits has been limited to (\\d+)\\.?");
    private static final Pattern NAMESPACED = Pattern.compile("\\{?\"[^\"]*\":([A-Za-z0-9]+)\\}?");

    /** Friendly names for the ISO 20022 types that fail most often. */
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("BICFIDec2014Identifier", "a BIC (8 or 11 characters, for example AAAAGB2LXXX)"),
            Map.entry("AnyBICDec2014Identifier", "a BIC (8 or 11 characters, for example AAAAGB2LXXX)"),
            Map.entry("UUIDv4Identifier", "a UETR (a lowercase UUID version 4)"),
            Map.entry("IBAN2007Identifier", "an IBAN (country code, two check digits, then letters and digits, no spaces)"),
            Map.entry("CountryCode", "a two-letter ISO country code, for example GB"),
            Map.entry("ActiveCurrencyCode", "a three-letter ISO currency code, for example EUR"),
            Map.entry("ActiveOrHistoricCurrencyCode", "a three-letter ISO currency code, for example EUR"),
            Map.entry("LEIIdentifier", "an LEI (20 characters)"),
            Map.entry("Exact4AlphaNumericText", "exactly 4 letters or digits"));

    private SchemaMessages() {
    }

    public static Explained explain(String raw) {
        Matcher m;
        if ((m = PATTERN.matcher(raw)).matches()) {
            String expected = TYPES.getOrDefault(m.group(2), "the format of type " + m.group(2));
            return new Explained("'" + m.group(1) + "' is not in the required format: this field must be " + expected + ".",
                    "Correct the value so it matches the format. Check for spaces, lowercase or uppercase letters and length.");
        }
        if ((m = WRONG_PLACE.matcher(raw)).matches()) {
            String found = clean(m.group(1));
            return new Explained("Element " + found + " is not allowed at this position. Expected next: "
                    + list(m.group(2)) + ".",
                    "ISO 20022 fixes the order of elements. Move " + found + " to its correct place, add the missing"
                            + " element before it, or remove it if it does not belong in this message.");
        }
        if ((m = NOT_ALLOWED.matcher(raw)).matches()) {
            String found = clean(m.group(1));
            return new Explained("Element " + found + " is not allowed here: nothing more is expected at this point.",
                    "Remove " + found + " or move it inside the element where it belongs.");
        }
        if ((m = INCOMPLETE.matcher(raw)).matches()) {
            String parent = clean(m.group(1));
            return new Explained(parent + " is incomplete: it is missing " + list(m.group(2)) + ".",
                    "Add the missing element inside " + parent + ".");
        }
        if ((m = MAX_LENGTH.matcher(raw)).matches()) {
            return new Explained("'" + m.group(1) + "' is " + m.group(2) + " characters long; the maximum here is "
                    + m.group(3) + ".", "Shorten the value to " + m.group(3) + " characters or fewer.");
        }
        if ((m = MIN_LENGTH.matcher(raw)).matches()) {
            return new Explained("This field is empty or too short (" + m.group(2) + " characters); the minimum is "
                    + m.group(3) + ".", "Fill in the value, or remove the element if it is optional.");
        }
        if ((m = ENUMERATION.matcher(raw)).matches()) {
            return new Explained("'" + m.group(1) + "' is not an allowed code here. Allowed: " + m.group(2) + ".",
                    "Use one of the allowed codes.");
        }
        if ((m = DATATYPE.matcher(raw)).matches()) {
            return new Explained("'" + m.group(1) + "' is not a valid " + dataType(m.group(2)) + ".",
                    "Write it as " + example(m.group(2)) + ".");
        }
        if ((m = FRACTION.matcher(raw)).matches()) {
            return new Explained("'" + m.group(1) + "' has " + m.group(2) + " decimal places; the schema allows "
                    + m.group(3) + ".", "Round the amount to " + m.group(3) + " decimal places or fewer.");
        }
        if ((m = TOTAL_DIGITS.matcher(raw)).matches()) {
            return new Explained("'" + m.group(1) + "' has " + m.group(2) + " digits; the schema allows " + m.group(3) + ".",
                    "Check the amount: it is longer than ISO 20022 allows.");
        }
        return new Explained(clean(raw.replaceFirst("^cvc-[\\w.-]+: ", "")),
                "Check this element's name, order and format against the pacs.008.001.08 schema.");
    }

    private static String clean(String text) {
        return NAMESPACED.matcher(text).replaceAll("$1").replace("'", "");
    }

    private static String list(String elements) {
        String[] names = clean(elements).split(",\\s*");
        if (names.length == 1) {
            return names[0];
        }
        return String.join(", ", java.util.Arrays.copyOf(names, names.length - 1)) + " or " + names[names.length - 1];
    }

    private static String dataType(String type) {
        return switch (type) {
            case "decimal" -> "number";
            case "date" -> "date";
            case "dateTime" -> "date and time";
            case "boolean" -> "true or false value";
            default -> type + " value";
        };
    }

    private static String example(String type) {
        return switch (type) {
            case "decimal" -> "digits with a dot for decimals, for example 12500.00";
            case "date" -> "YYYY-MM-DD, for example 2026-12-18";
            case "dateTime" -> "YYYY-MM-DDThh:mm:ss with an offset, for example 2026-12-18T09:30:00+00:00";
            case "boolean" -> "true or false";
            default -> "a valid " + type;
        };
    }
}
