package dev.projectmax.rules;

import dev.projectmax.core.Finding;
import dev.projectmax.core.PaymentDocument;
import dev.projectmax.core.Rule;
import dev.projectmax.core.SchemaCheck;
import dev.projectmax.core.Validator;
import org.w3c.dom.Element;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import static dev.projectmax.core.PaymentDocument.child;
import static dev.projectmax.core.PaymentDocument.text;

/**
 * Rules for a cross-border customer credit transfer (pacs.008.001.08) under CBPR+.
 *
 * <p>Every rule is written from public standards in our own words. Rules marked
 * "verify" in docs/rules.md still need checking against the CBPR+ usage guideline on MyStandards.
 */
public final class Pacs008CbprRules {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08";
    public static final String XSD = "/xsd/pacs.008.001.08.xsd";

    static final String CBPR = "CBPR+ pacs.008 usage guideline";
    private static final String TX = "FIToFICstmrCdtTrf/CdtTrfTxInf";
    private static final String HDR = "FIToFICstmrCdtTrf/GrpHdr";

    private static final Pattern UETR = Pattern.compile(
            "[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}");
    private static final Pattern BIC = Pattern.compile("[A-Z0-9]{4}[A-Z]{2}[A-Z0-9]{2}([A-Z0-9]{3})?");
    private static final Set<String> SETTLEMENT_METHODS = Set.of("INDA", "INGA", "COVE");
    private static final Set<String> CHARGE_BEARERS = Set.of("DEBT", "CRED", "SHAR");

    private Pacs008CbprRules() {
    }

    /** A ready-to-use validator for pacs.008.001.08 under CBPR+. */
    public static Validator validator() {
        return new Validator(NAMESPACE, SchemaCheck.fromClasspath(XSD), all());
    }

    public static List<Rule> all() {
        return List.of(
                oneTransaction(),
                settlementMethod(),
                uetr(),
                settlementDate(),
                chargeBearer(),
                agentsPresent(),
                bicFormat(),
                currencyCode(),
                amountPositive(),
                amountDecimals(),
                iban(),
                AddressRules.fullyUnstructured(),
                AddressRules.townAndCountry(),
                AddressRules.hybridLineLimit(),
                AddressRules.countryCode());
    }

    static Rule oneTransaction() {
        return Rule.of("GRP-001", "Exactly one transaction per message", CBPR, doc -> {
            List<Finding> out = new ArrayList<>();
            Optional<Element> header = doc.first(HDR);
            String declared = header.flatMap(h -> text(h, "NbOfTxs")).orElse("");
            if (!"1".equals(declared)) {
                Element at = header.flatMap(h -> child(h, "NbOfTxs")).orElse(header.orElse(doc.root()));
                out.add(Finding.error("GRP-001", at,
                        "Number of transactions is \"" + declared + "\"; CBPR+ allows exactly one transaction per pacs.008.",
                        "Set GrpHdr/NbOfTxs to 1 and send each payment as its own message."));
            }
            int actual = doc.find(TX).size();
            if (actual != 1) {
                out.add(Finding.error("GRP-001", header.orElse(doc.root()),
                        "The message contains " + actual + " transactions (CdtTrfTxInf); CBPR+ allows exactly one.",
                        "Split the payments into separate messages, one CdtTrfTxInf each."));
            }
            return out;
        });
    }

    static Rule settlementMethod() {
        return Rule.of("GRP-002", "Settlement method must be INDA, INGA or COVE", CBPR, doc -> {
            Optional<Element> header = doc.first(HDR);
            Optional<Element> method = header.flatMap(h -> child(h, "SttlmInf/SttlmMtd"));
            String value = method.map(m -> m.getTextContent().trim()).orElse("");
            if (SETTLEMENT_METHODS.contains(value)) {
                return List.of();
            }
            String message = value.isEmpty()
                    ? "Settlement method (SttlmInf/SttlmMtd) is missing."
                    : "Settlement method \"" + value + "\" is not used in CBPR+; " + ("CLRG".equals(value)
                    ? "CLRG means settlement through a clearing system, which does not apply on the Swift network."
                    : "allowed values are INDA, INGA and COVE.");
            return List.of(Finding.error("GRP-002", method.orElse(header.orElse(doc.root())), message,
                    "Use INDA when the receiving (instructed) bank settles by debiting the sender's account it holds,"
                            + " INGA when the sending (instructing) bank settles by crediting the receiver's account it"
                            + " holds, or COVE when a separate cover payment (pacs.009 COV) moves the money."));
        });
    }

    static Rule uetr() {
        return Rule.of("TX-001", "UETR must be present and be a lowercase UUID version 4", CBPR, doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element tx : doc.find(TX)) {
                Optional<Element> uetr = child(tx, "PmtId/UETR");
                if (uetr.isEmpty()) {
                    out.add(Finding.error("TX-001", child(tx, "PmtId").orElse(tx),
                            "The UETR (unique end-to-end transaction reference) is missing; CBPR+ requires it for tracking.",
                            "Generate a UUID version 4 in lowercase, for example 8a562c67-ca16-48ba-b074-65581be6f001,"
                                    + " and keep it unchanged along the whole payment chain."));
                } else {
                    String value = uetr.get().getTextContent().trim();
                    if (!UETR.matcher(value).matches()) {
                        String hint = value.equals(value.toLowerCase()) ? "" : " It contains uppercase letters.";
                        out.add(Finding.error("TX-001", uetr.get(),
                                "UETR \"" + value + "\" is not a lowercase UUID version 4." + hint,
                                "Use the pattern xxxxxxxx-xxxx-4xxx-[89ab]xxx-xxxxxxxxxxxx with lowercase hex digits."));
                    }
                }
            }
            return out;
        });
    }

    static Rule settlementDate() {
        return Rule.of("DATE-001", "Interbank settlement date must be present and not before the creation date", CBPR, doc -> {
            List<Finding> out = new ArrayList<>();
            Optional<LocalDate> created = doc.first(HDR).flatMap(h -> text(h, "CreDtTm")).flatMap(Pacs008CbprRules::dateOf);
            for (Element tx : doc.find(TX)) {
                Optional<Element> dateElement = child(tx, "IntrBkSttlmDt");
                if (dateElement.isEmpty()) {
                    out.add(Finding.error("DATE-001", tx, "Interbank settlement date (IntrBkSttlmDt) is missing.",
                            "Add the date the payment settles between the banks, in YYYY-MM-DD format."));
                    continue;
                }
                Optional<LocalDate> settles = dateOf(dateElement.get().getTextContent().trim());
                if (settles.isEmpty()) {
                    out.add(Finding.error("DATE-001", dateElement.get(), "Interbank settlement date is not a valid date.",
                            "Use the YYYY-MM-DD format, for example 2026-12-18."));
                } else if (created.isPresent() && settles.get().isBefore(created.get())) {
                    out.add(Finding.warning("DATE-001", dateElement.get(),
                            "Settlement date " + settles.get() + " is before the message creation date " + created.get() + ".",
                            "Check the dates: a payment is normally created on or before the day it settles."));
                }
            }
            return out;
        });
    }

    static Rule chargeBearer() {
        return Rule.of("TX-002", "Charge bearer must be DEBT, CRED or SHAR", CBPR, doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element tx : doc.find(TX)) {
                Optional<Element> bearer = child(tx, "ChrgBr");
                String value = bearer.map(b -> b.getTextContent().trim()).orElse("");
                if (CHARGE_BEARERS.contains(value)) {
                    continue;
                }
                String message = value.isEmpty() ? "Charge bearer (ChrgBr) is missing."
                        : "SLEV".equals(value)
                        ? "Charge bearer SLEV (following the service level) is not allowed in CBPR+."
                        : "Charge bearer \"" + value + "\" is not allowed in CBPR+.";
                out.add(Finding.error("TX-002", bearer.orElse(tx), message,
                        "Use DEBT (payer pays all charges, like MT103 OUR), CRED (payee pays, like BEN) or SHAR (shared, like SHA)."));
            }
            return out;
        });
    }

    static Rule agentsPresent() {
        return Rule.of("AGT-002", "Instructing and instructed agents must be identified by BIC", CBPR, doc -> {
            List<Finding> out = new ArrayList<>();
            Optional<Element> header = doc.first(HDR);
            for (Element tx : doc.find(TX)) {
                for (String agent : List.of("InstgAgt", "InstdAgt")) {
                    boolean present = text(tx, agent + "/FinInstnId/BICFI").isPresent()
                            || header.flatMap(h -> text(h, agent + "/FinInstnId/BICFI")).isPresent();
                    if (!present) {
                        String role = agent.equals("InstgAgt") ? "Instructing agent" : "Instructed agent";
                        out.add(Finding.error("AGT-002", tx, role + " (" + agent + ") BIC is missing.",
                                "Add " + agent + "/FinInstnId/BICFI with the BIC of the bank "
                                        + (agent.equals("InstgAgt") ? "sending" : "receiving") + " this message."));
                    }
                }
            }
            return out;
        });
    }

    static Rule bicFormat() {
        return Rule.of("AGT-001", "Every BIC must have a valid 8 or 11 character format", "ISO 9362 (BIC)", doc -> {
            List<Finding> out = new ArrayList<>();
            List<Element> bics = new ArrayList<>(doc.descendants("BICFI"));
            bics.addAll(doc.descendants("AnyBIC"));
            for (Element bic : bics) {
                String value = bic.getTextContent() == null ? "" : bic.getTextContent();
                if (!BIC.matcher(value).matches()) {
                    out.add(Finding.error("AGT-001", bic, "\"" + value + "\" is not a valid BIC.",
                            "A BIC is 8 or 11 characters with no spaces: 4 for the bank, 2 letters for the country,"
                                    + " 2 for the location and an optional 3 for the branch, for example AAAAGB2LXXX."));
                }
            }
            return out;
        });
    }

    static Rule currencyCode() {
        return Rule.of("CCY-001", "Currency codes must be valid ISO 4217 codes", "ISO 4217", doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element amount : doc.withAttribute("Ccy")) {
                String code = amount.getAttribute("Ccy");
                if (currency(code).isEmpty()) {
                    out.add(Finding.error("CCY-001", amount, "\"" + code + "\" is not a valid ISO 4217 currency code.",
                            "Use the three-letter ISO currency code, for example GBP, EUR or USD."));
                }
            }
            return out;
        });
    }

    static Rule amountPositive() {
        return Rule.of("AMT-002", "Amounts must be numbers greater than zero", "ISO 20022 amount format", doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element amount : doc.withAttribute("Ccy")) {
                Optional<BigDecimal> value = decimal(amount.getTextContent());
                if (value.isEmpty()) {
                    out.add(Finding.error("AMT-002", amount, "Amount \"" + amount.getTextContent().trim() + "\" is not a number.",
                            "Write the amount with digits and a dot for decimals, for example 12500.00."));
                } else if (value.get().signum() <= 0) {
                    out.add(Finding.error("AMT-002", amount, "Amount must be greater than zero.",
                            "Correct the amount. A refund or reversal uses its own message type."));
                }
            }
            return out;
        });
    }

    static Rule amountDecimals() {
        return Rule.of("AMT-001", "Amount decimals must not exceed the currency's minor units", "ISO 4217 minor units / CBPR+", doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element amount : doc.withAttribute("Ccy")) {
                Optional<Currency> currency = currency(amount.getAttribute("Ccy"));
                Optional<BigDecimal> value = decimal(amount.getTextContent());
                if (currency.isEmpty() || value.isEmpty() || currency.get().getDefaultFractionDigits() < 0) {
                    continue;
                }
                int allowed = currency.get().getDefaultFractionDigits();
                int used = Math.max(0, value.get().scale());
                if (used > allowed) {
                    out.add(Finding.error("AMT-001", amount,
                            "Amount " + amount.getTextContent().trim() + " " + currency.get().getCurrencyCode() + " has "
                                    + used + " decimal places; " + currency.get().getCurrencyCode() + " allows "
                                    + allowed + ".",
                            allowed == 0 ? "Remove the decimal part: " + currency.get().getCurrencyCode()
                                    + " amounts are whole numbers." : "Round the amount to " + allowed + " decimal places."));
                }
            }
            return out;
        });
    }

    static Rule iban() {
        return Rule.of("ACC-001", "IBANs must have a valid format and check digits", "ISO 13616 (IBAN)", doc -> {
            List<Finding> out = new ArrayList<>();
            for (Element ibanElement : doc.descendants("IBAN")) {
                String value = ibanElement.getTextContent() == null ? "" : ibanElement.getTextContent().trim();
                if (!Iban.hasValidFormat(value)) {
                    out.add(Finding.error("ACC-001", ibanElement, "\"" + value + "\" is not in IBAN format.",
                            "An IBAN starts with a two-letter country code and two check digits, with no spaces,"
                                    + " for example GB82WEST12345698765432."));
                } else if (!Iban.isValid(value)) {
                    out.add(Finding.error("ACC-001", ibanElement,
                            "IBAN " + value + " fails the check-digit test, so at least one character is wrong.",
                            "Ask the payer to confirm the IBAN. Do not change digits to make it pass."));
                }
            }
            return out;
        });
    }

    private static Optional<Currency> currency(String code) {
        try {
            return Optional.of(Currency.getInstance(code));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static Optional<BigDecimal> decimal(String text) {
        try {
            return Optional.of(new BigDecimal(text.trim()));
        } catch (NumberFormatException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static Optional<LocalDate> dateOf(String text) {
        try {
            return Optional.of(LocalDate.parse(text));
        } catch (DateTimeParseException ignored) {
            // try date-time forms below
        }
        try {
            return Optional.of(OffsetDateTime.parse(text).toLocalDate());
        } catch (DateTimeParseException ignored) {
            // try a local date-time below
        }
        try {
            return Optional.of(LocalDateTime.parse(text).toLocalDate());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
