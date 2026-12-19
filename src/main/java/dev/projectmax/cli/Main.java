package dev.projectmax.cli;

import dev.projectmax.core.Rule;
import dev.projectmax.core.ValidationReport;
import dev.projectmax.core.Validator;
import dev.projectmax.rules.Pacs008CbprRules;
import dev.projectmax.web.WebServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Command line entry point.
 *
 * <pre>
 *   project-max validate &lt;file.xml&gt;... [--json]
 *   project-max rules
 * </pre>
 *
 * Exit codes: 0 all messages valid, 1 at least one message has errors, 2 usage or file error.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length == 0) {
            return usage();
        }
        Validator validator = Pacs008CbprRules.validator();
        return switch (args[0]) {
            case "rules" -> listRules(validator);
            case "serve" -> serve();
            case "validate" -> validate(validator, List.of(args).subList(1, args.length));
            default -> usage();
        };
    }

    private static int validate(Validator validator, List<String> arguments) {
        boolean json = arguments.contains("--json");
        List<String> files = new ArrayList<>(arguments);
        files.remove("--json");
        if (files.isEmpty()) {
            return usage();
        }
        boolean allValid = true;
        for (String file : files) {
            byte[] xml;
            try {
                xml = Files.readAllBytes(Path.of(file));
            } catch (IOException e) {
                System.err.println("Cannot read " + file + ": " + e.getMessage());
                return 2;
            }
            ValidationReport report = validator.validate(xml);
            allValid &= report.isValid();
            System.out.println(json ? ReportPrinter.json(file, report) : ReportPrinter.text(file, report));
        }
        return allValid ? 0 : 1;
    }

    private static int listRules(Validator validator) {
        System.out.printf("%-10s %-75s %s%n", "Rule", "What it checks", "Source");
        for (Rule rule : validator.rules()) {
            System.out.printf("%-10s %-75s %s%n", rule.id(), rule.description(), rule.source());
        }
        return 0;
    }

    /** Starts the demo web server on $PORT (default 8080) and keeps running. */
    private static int serve() {
        int port = 8080;
        String fromEnv = System.getenv("PORT");
        if (fromEnv != null && fromEnv.matches("\\d{1,5}")) {
            port = Integer.parseInt(fromEnv);
        }
        try {
            WebServer server = WebServer.start(port);
            System.out.println("Project Max demo running on http://localhost:" + server.port());
            Thread.currentThread().join();
            return 0;
        } catch (IOException e) {
            System.err.println("Cannot start the web server: " + e.getMessage());
            return 2;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 0;
        }
    }

    private static int usage() {
        System.err.println("""
                Project Max - ISO 20022 pacs.008 (CBPR+) validator

                Usage:
                  project-max validate <file.xml>... [--json]   check one or more messages
                  project-max rules                             list every rule
                  project-max serve                             start the demo web page on $PORT (default 8080)
                """);
        return 2;
    }
}
