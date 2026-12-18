package dev.projectmax.rules;

import java.math.BigInteger;
import java.util.regex.Pattern;

/** IBAN format and ISO 13616 mod-97 checksum. */
public final class Iban {

    private static final Pattern FORMAT = Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}");
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);

    private Iban() {
    }

    public static boolean hasValidFormat(String iban) {
        return iban != null && FORMAT.matcher(iban).matches();
    }

    /** True when the format is right and the check digits pass mod 97. */
    public static boolean isValid(String iban) {
        if (!hasValidFormat(iban)) {
            return false;
        }
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder();
        for (char c : rearranged.toCharArray()) {
            digits.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(digits.toString()).mod(NINETY_SEVEN).intValue() == 1;
    }
}
