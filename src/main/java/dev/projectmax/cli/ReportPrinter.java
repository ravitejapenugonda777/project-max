package dev.projectmax.cli;

import dev.projectmax.core.Finding;
import dev.projectmax.core.Severity;
import dev.projectmax.core.ValidationReport;

import java.util.List;
import java.util.stream.Collectors;

/** Formats a report as readable text or as JSON. */
public final class ReportPrinter {

    private ReportPrinter() {
    }

    public static String text(String source, ValidationReport report) {
        StringBuilder out = new StringBuilder();
        long errors = report.count(Severity.ERROR);
        long warnings = report.count(Severity.WARNING);
        out.append(source).append(" (").append(report.messageType()).append("): ")
                .append(report.isValid() ? "VALID" : "INVALID")
                .append(" - ").append(errors).append(errors == 1 ? " error, " : " errors, ")
                .append(warnings).append(warnings == 1 ? " warning" : " warnings").append('\n');
        for (Finding f : report.findings()) {
            out.append('\n')
                    .append(String.format("%-7s %-10s %s%n", f.severity(), f.ruleId(), f.path()))
                    .append("        ").append(f.message()).append('\n')
                    .append("        Fix: ").append(f.fix()).append('\n');
        }
        return out.toString();
    }

    public static String json(String source, ValidationReport report) {
        String findings = report.findings().stream().map(ReportPrinter::json).collect(Collectors.joining(",\n    "));
        return "{\n"
                + "  \"source\": " + quote(source) + ",\n"
                + "  \"messageType\": " + quote(report.messageType()) + ",\n"
                + "  \"valid\": " + report.isValid() + ",\n"
                + "  \"errors\": " + report.count(Severity.ERROR) + ",\n"
                + "  \"warnings\": " + report.count(Severity.WARNING) + ",\n"
                + "  \"findings\": [" + (findings.isEmpty() ? "" : "\n    " + findings + "\n  ") + "]\n"
                + "}\n";
    }

    private static String json(Finding f) {
        return "{" + String.join(", ", List.of(
                "\"ruleId\": " + quote(f.ruleId()),
                "\"severity\": " + quote(f.severity().name()),
                "\"path\": " + quote(f.path()),
                "\"message\": " + quote(f.message()),
                "\"fix\": " + quote(f.fix()))) + "}";
    }

    public static String quote(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
