package dev.projectmax.core;

import org.w3c.dom.Element;

/**
 * One problem found in a payment message.
 *
 * @param ruleId   stable identifier of the rule that raised it, for example ADDR-001
 * @param severity how serious it is
 * @param path     where it is: an XPath-style location, or a line and column for schema errors
 * @param message  what is wrong, in plain English
 * @param fix      how to fix it, in plain English
 */
public record Finding(String ruleId, Severity severity, String path, String message, String fix) {

    public static Finding error(String ruleId, Element at, String message, String fix) {
        return new Finding(ruleId, Severity.ERROR, PaymentDocument.pathOf(at), message, fix);
    }

    public static Finding warning(String ruleId, Element at, String message, String fix) {
        return new Finding(ruleId, Severity.WARNING, PaymentDocument.pathOf(at), message, fix);
    }
}
