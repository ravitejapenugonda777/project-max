package dev.projectmax.core;

import java.util.List;
import java.util.function.Function;

/** A single check applied to a parsed payment message. */
public interface Rule {

    /** Stable identifier, for example ADDR-001. */
    String id();

    /** One line describing what the rule checks. */
    String description();

    /** Where the rule comes from, for example the CBPR+ usage guideline or ISO 4217. */
    String source();

    List<Finding> check(PaymentDocument document);

    static Rule of(String id, String description, String source, Function<PaymentDocument, List<Finding>> check) {
        return new Rule() {
            @Override public String id() { return id; }
            @Override public String description() { return description; }
            @Override public String source() { return source; }
            @Override public List<Finding> check(PaymentDocument document) { return check.apply(document); }
        };
    }
}
