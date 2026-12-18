package dev.projectmax.core;

import java.util.List;

/** The result of validating one message: its type and every finding, in the order found. */
public record ValidationReport(String messageType, List<Finding> findings) {

    public ValidationReport {
        findings = List.copyOf(findings);
    }

    public long count(Severity severity) {
        return findings.stream().filter(f -> f.severity() == severity).count();
    }

    /** A message is valid when it has no errors. Warnings and information do not block it. */
    public boolean isValid() {
        return count(Severity.ERROR) == 0;
    }
}
