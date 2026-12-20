package dev.projectmax.status;

import dev.projectmax.core.MessageParseException;
import dev.projectmax.core.PaymentDocument;
import org.w3c.dom.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static dev.projectmax.core.PaymentDocument.child;
import static dev.projectmax.core.PaymentDocument.text;

/**
 * Reads a pacs.002 payment status report and explains each transaction's status in plain English:
 * which original payment it refers to, whether it was accepted or rejected, why, and what to do.
 */
public final class StatusExplainer {

    private static final String NAMESPACE_PREFIX = "urn:iso:std:iso:20022:tech:xsd:pacs.002.";

    /** One reason given for a status, with the explanation when the code is known. */
    public record Reason(String code, String additionalInfo, Optional<ReasonCodes.ReasonCode> explained) {
    }

    /** The status of one original payment. */
    public record TransactionStatus(String originalMessageId, String originalEndToEndId, String originalUetr,
                                    String status, String statusMeaning, List<Reason> reasons) {
    }

    /** The whole report, or an error message when the input is not a pacs.002. */
    public record Explanation(String messageType, String error, List<TransactionStatus> transactions) {
    }

    private StatusExplainer() {
    }

    public static Explanation explain(byte[] xml) {
        PaymentDocument document;
        try {
            document = PaymentDocument.parse(xml);
        } catch (MessageParseException e) {
            return new Explanation("unknown", "This is not readable XML: " + e.getMessage(), List.of());
        }
        if (!document.namespace().startsWith(NAMESPACE_PREFIX)) {
            return new Explanation(document.messageType(), "This is a " + document.messageType()
                    + " message. The rejection explainer reads pacs.002 payment status reports.", List.of());
        }

        List<TransactionStatus> transactions = new ArrayList<>();
        Optional<String> groupMessageId = document.first("FIToFIPmtStsRpt/OrgnlGrpInfAndSts")
                .flatMap(g -> text(g, "OrgnlMsgId"));
        for (Element tx : document.find("FIToFIPmtStsRpt/TxInfAndSts")) {
            String status = text(tx, "TxSts").orElse("");
            transactions.add(new TransactionStatus(
                    text(tx, "OrgnlGrpInf/OrgnlMsgId").or(() -> groupMessageId).orElse(""),
                    text(tx, "OrgnlEndToEndId").orElse(""),
                    text(tx, "OrgnlUETR").orElse(""),
                    status,
                    ReasonCodes.status(status),
                    reasons(tx)));
        }
        // A report can also carry a status for the whole original message instead of per transaction.
        if (transactions.isEmpty()) {
            for (Element group : document.find("FIToFIPmtStsRpt/OrgnlGrpInfAndSts")) {
                String status = text(group, "GrpSts").orElse("");
                transactions.add(new TransactionStatus(text(group, "OrgnlMsgId").orElse(""), "", "", status,
                        ReasonCodes.status(status), reasons(group)));
            }
        }
        if (transactions.isEmpty()) {
            return new Explanation(document.messageType(), "No transaction status was found in this pacs.002.", List.of());
        }
        return new Explanation(document.messageType(), null, transactions);
    }

    private static List<Reason> reasons(Element parent) {
        List<Reason> out = new ArrayList<>();
        for (Element info : PaymentDocument.children(parent, "StsRsnInf")) {
            String code = text(info, "Rsn/Cd").or(() -> text(info, "Rsn/Prtry")).orElse("");
            String additional = String.join(" ", PaymentDocument.children(info, "AddtlInf").stream()
                    .map(e -> e.getTextContent().trim()).toList());
            out.add(new Reason(code, additional, ReasonCodes.find(code)));
        }
        return out;
    }

    /** Builds the JSON the web page reads. */
    public static String toJson(Explanation e) {
        StringBuilder out = new StringBuilder("{\"messageType\": ").append(q(e.messageType()));
        out.append(", \"error\": ").append(e.error() == null ? "null" : q(e.error()));
        out.append(", \"transactions\": [");
        for (int i = 0; i < e.transactions().size(); i++) {
            TransactionStatus t = e.transactions().get(i);
            out.append(i == 0 ? "" : ", ").append("{\"originalMessageId\": ").append(q(t.originalMessageId()))
                    .append(", \"originalEndToEndId\": ").append(q(t.originalEndToEndId()))
                    .append(", \"originalUetr\": ").append(q(t.originalUetr()))
                    .append(", \"status\": ").append(q(t.status()))
                    .append(", \"statusMeaning\": ").append(q(t.statusMeaning()))
                    .append(", \"reasons\": [");
            for (int j = 0; j < t.reasons().size(); j++) {
                Reason r = t.reasons().get(j);
                out.append(j == 0 ? "" : ", ").append("{\"code\": ").append(q(r.code()))
                        .append(", \"additionalInfo\": ").append(q(r.additionalInfo()))
                        .append(", \"explained\": ").append(r.explained().map(StatusExplainer::json).orElse("null"))
                        .append('}');
            }
            out.append("]}");
        }
        return out.append("]}").toString();
    }

    public static String json(ReasonCodes.ReasonCode c) {
        return "{\"code\": " + q(c.code()) + ", \"name\": " + q(c.name()) + ", \"meaning\": " + q(c.meaning())
                + ", \"likelyCause\": " + q(c.likelyCause()) + ", \"action\": " + q(c.action())
                + ", \"preventedBy\": [" + String.join(", ", c.preventedBy().stream().map(StatusExplainer::q).toList()) + "]}";
    }

    private static String q(String value) {
        return dev.projectmax.cli.ReportPrinter.quote(value == null ? "" : value);
    }
}
