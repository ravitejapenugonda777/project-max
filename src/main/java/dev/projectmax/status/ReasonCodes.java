package dev.projectmax.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Plain-English explanations of the ISO 20022 external status and return reason codes that
 * appear most often in pacs.002 rejections and pacs.004 returns.
 *
 * <p>Code names follow the ISO 20022 external code sets; the explanations, likely causes and
 * actions are our own words. {@code preventedBy} lists the Project Max rules that catch the
 * underlying data problem before a payment is sent, where one exists.
 */
public final class ReasonCodes {

    /**
     * @param code        the four-character code, for example RR03
     * @param name        the ISO name of the code
     * @param meaning     what it means, in plain English
     * @param likelyCause the most common reason it happens
     * @param action      what to do next
     * @param preventedBy Project Max rule IDs that would have caught it before sending
     */
    public record ReasonCode(String code, String name, String meaning, String likelyCause, String action,
                             List<String> preventedBy) {
    }

    private static final Map<String, ReasonCode> CODES = new LinkedHashMap<>();

    private static void add(String code, String name, String meaning, String cause, String action, String... rules) {
        CODES.put(code, new ReasonCode(code, name, meaning, cause, action, List.of(rules)));
    }

    static {
        add("AC01", "IncorrectAccountNumber",
                "The account number is wrong or does not exist at the receiving bank.",
                "A typing mistake in the account number or IBAN, or an account at a different bank.",
                "Confirm the account details with the beneficiary, then send a new payment. Do not guess digits.",
                "ACC-001");
        add("AC03", "InvalidCreditorAccountNumber",
                "The creditor's account number is not valid.",
                "Wrong or outdated beneficiary account details.",
                "Get the correct account details from the beneficiary and resend.",
                "ACC-001");
        add("AC04", "ClosedAccountNumber",
                "The account has been closed.",
                "The beneficiary moved banks or closed the account; the payer used old details.",
                "Ask the beneficiary for their current account details. No format check can detect a closed account.");
        add("AC06", "BlockedAccount",
                "The account is blocked, so it cannot receive or send this payment.",
                "Legal, fraud or compliance restrictions on the account.",
                "Contact the beneficiary; the receiving bank will not give details for confidentiality reasons.");
        add("AG01", "TransactionForbidden",
                "This type of payment is not allowed on the account.",
                "The account type does not accept this payment, for example a savings account that refuses external credits.",
                "Ask the beneficiary for an account that accepts this type of payment.");
        add("AGNT", "IncorrectAgent",
                "A bank in the chain is wrong or should not be involved.",
                "Wrong intermediary or creditor bank in the routing.",
                "Check the beneficiary bank and any intermediary banks against the beneficiary's instructions and your routing data.",
                "AGT-001", "AGT-002");
        add("AM04", "InsufficientFunds",
                "There was not enough money to cover the payment.",
                "Not enough balance or credit line at the time of processing.",
                "Fund the account or wait for funds, then resend.");
        add("AM05", "Duplication",
                "The payment looks like a duplicate of one already received.",
                "The same payment was sent twice, often after a timeout or a manual resend.",
                "Check whether the first payment arrived before sending again. Track it by its UETR.");
        add("AM09", "WrongAmount",
                "The amount is not what was expected.",
                "The amount does not match an agreement or invoice.",
                "Confirm the right amount with the beneficiary.");
        add("BE01", "InconsistentWithEndCustomer",
                "The name does not match the account holder.",
                "The beneficiary name and the account number belong to different people or companies.",
                "Confirm the exact account name with the beneficiary.");
        add("BE04", "MissingCreditorAddress",
                "The creditor's address is missing or incomplete.",
                "No address, or an address without the fields the receiving bank needs.",
                "Add a structured or hybrid address with at least town and country, then resend.",
                "ADDR-001", "ADDR-002", "ADDR-003");
        add("CURR", "IncorrectCurrency",
                "The currency is wrong for this account or route.",
                "The account cannot receive this currency, or the currency code is invalid.",
                "Check the currency the beneficiary's account accepts.",
                "CCY-001");
        add("CUST", "RequestedByCustomer",
                "The customer asked for the payment to be stopped or returned.",
                "The payer cancelled, or the beneficiary refused the payment.",
                "Talk to the customer who requested it before taking further action.");
        add("DT01", "InvalidDate",
                "A date in the message is invalid.",
                "A wrong settlement date, or a date in the wrong format.",
                "Correct the date and resend.",
                "DATE-001", "SCHEMA-001");
        add("DUPL", "DuplicatePayment",
                "The payment was a duplicate and is being returned.",
                "The same payment was sent more than once.",
                "Reconcile with the original payment; no resend is needed if the first one arrived.");
        add("FF01", "InvalidFileFormat",
                "The message is not in a valid format.",
                "Fields in the wrong order, missing mandatory fields or values in the wrong format.",
                "Validate the message against the schema, fix the errors and resend.",
                "SCHEMA-001", "PARSE-001");
        add("FOCR", "FollowingCancellationRequest",
                "The payment is returned because the sender asked to cancel it.",
                "A camt.056 cancellation request was sent and accepted.",
                "No action needed if the cancellation was intended; reconcile the returned funds.");
        add("MD07", "EndCustomerDeceased",
                "The beneficiary has died.",
                "The account holder is deceased.",
                "Contact the payer; the funds need to go to the estate through the proper process.");
        add("MS02", "NotSpecifiedReasonCustomerGenerated",
                "The customer refused or returned it without giving a reason.",
                "The beneficiary or payer chose not to say why.",
                "Contact the customer to find out what happened.");
        add("MS03", "NotSpecifiedReasonAgentGenerated",
                "A bank refused it without giving a reason.",
                "Often a compliance or internal policy decision the bank will not explain.",
                "Ask the bank through an investigation, quoting the UETR. Check any additional information in the message.");
        add("NARR", "Narrative",
                "The reason is given in free text, not as a code.",
                "The bank's reason does not fit a standard code.",
                "Read the additional information in the message.");
        add("RC01", "BankIdentifierIncorrect",
                "A bank identifier, usually a BIC, is wrong or not recognised.",
                "A typing mistake in the BIC, or an outdated BIC.",
                "Check the BIC against the beneficiary's instructions or a BIC directory and resend.",
                "AGT-001");
        add("RR01", "MissingDebtorAccountOrIdentification",
                "The payer's account or identification is missing.",
                "Regulatory payer information not provided in full.",
                "Add the debtor's account number or identification and resend.");
        add("RR02", "MissingDebtorNameOrAddress",
                "The payer's name or address is missing or incomplete.",
                "Payer details not complete enough for regulatory checks.",
                "Add the debtor's name and a structured address with at least town and country.",
                "ADDR-001", "ADDR-002");
        add("RR03", "MissingCreditorNameOrAddress",
                "The beneficiary's name or address is missing or incomplete.",
                "Creditor details not complete enough for sanctions and regulatory checks, often a missing town or country.",
                "Add the creditor's name and a structured address with at least town and country, then resend.",
                "ADDR-001", "ADDR-002", "ADDR-003");
        add("RR04", "RegulatoryReason",
                "The payment was stopped for regulatory reasons.",
                "Sanctions, anti-money-laundering or other legal restrictions.",
                "Follow your compliance process. The bank is unlikely to share more detail.");
        add("TM01", "InvalidCutOffTime",
                "The payment arrived after the receiving bank's cut-off time.",
                "Sent too late in the day for same-day processing.",
                "Resend for the next business day, or send earlier in future.");
    }

    private ReasonCodes() {
    }

    public static Optional<ReasonCode> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(CODES.get(code.trim().toUpperCase()));
    }

    public static List<ReasonCode> all() {
        return List.copyOf(CODES.values());
    }

    /** Plain-English meaning of a transaction status code such as RJCT or ACSC. */
    public static String status(String code) {
        return switch (code == null ? "" : code.trim()) {
            case "RJCT" -> "Rejected: the payment was refused and did not go through.";
            case "ACSC" -> "Accepted and settled: the money has moved between the banks.";
            case "ACCC" -> "Accepted and credited: the money is in the creditor's account.";
            case "ACSP" -> "Accepted, settlement in progress.";
            case "ACCP" -> "Accepted after customer profile checks.";
            case "ACTC" -> "Accepted after technical validation; business checks still to come.";
            case "ACWC" -> "Accepted with a change; check what was changed.";
            case "PDNG" -> "Pending: the payment is on hold while the bank checks something.";
            case "RCVD" -> "Received: the bank has the message but has not processed it yet.";
            case "" -> "No status given.";
            default -> "Status " + code + ".";
        };
    }
}
