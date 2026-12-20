package dev.projectmax.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.projectmax.cli.ReportPrinter;
import dev.projectmax.core.ValidationReport;
import dev.projectmax.core.Validator;
import dev.projectmax.rules.Pacs008CbprRules;
import dev.projectmax.status.ReasonCodes;
import dev.projectmax.status.StatusExplainer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * A small web server for the public demo: one page plus a JSON API.
 *
 * <ul>
 *   <li>GET  /                        the demo page</li>
 *   <li>GET  /learn                   the learning page: payment journeys, message anatomy, glossary</li>
 *   <li>GET  /reject                  the rejection explainer page</li>
 *   <li>POST /api/explain-status      body = a pacs.002, response = each transaction's status explained</li>
 *   <li>GET  /api/reason-codes        every known reason code with its explanation</li>
 *   <li>GET  /api/status-samples/{file}.xml  one sample pacs.002</li>
 *   <li>POST /api/validate            body = the XML message, response = JSON report</li>
 *   <li>GET  /api/samples             sample names and the rules each one triggers</li>
 *   <li>GET  /api/samples/{file}.xml  one sample message</li>
 *   <li>GET  /health                  "ok", for the hosting platform</li>
 * </ul>
 *
 * Messages are validated in memory and never stored or logged.
 */
public final class WebServer {

    static final int MAX_BODY_BYTES = 1_000_000;
    private static final Pattern SAMPLE_NAME = Pattern.compile("[a-z0-9-]+\\.xml");

    private final HttpServer server;
    private final ExecutorService executor;
    private final Validator validator = Pacs008CbprRules.validator();

    private WebServer(HttpServer server) {
        this.server = server;
        this.executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);
        server.createContext("/", this::route);
    }

    /** Starts on the given port; 0 picks a free port. */
    public static WebServer start(int port) throws IOException {
        WebServer web = new WebServer(HttpServer.create(new InetSocketAddress(port), 0));
        web.server.start();
        return web;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    private void route(HttpExchange exchange) throws IOException {
        try (exchange) {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/") && method.equals("GET")) {
                sendResource(exchange, "/web/index.html", "text/html; charset=utf-8");
            } else if (path.equals("/learn") && method.equals("GET")) {
                sendResource(exchange, "/web/learn.html", "text/html; charset=utf-8");
            } else if (path.equals("/reject") && method.equals("GET")) {
                sendResource(exchange, "/web/reject.html", "text/html; charset=utf-8");
            } else if (path.equals("/api/explain-status") && method.equals("POST")) {
                explainStatus(exchange);
            } else if (path.equals("/api/reason-codes") && method.equals("GET")) {
                send(exchange, 200, "application/json; charset=utf-8", "[" + String.join(", ",
                        ReasonCodes.all().stream().map(StatusExplainer::json).toList()) + "]");
            } else if (path.startsWith("/api/status-samples/") && method.equals("GET")) {
                String name = path.substring("/api/status-samples/".length());
                if (SAMPLE_NAME.matcher(name).matches()) {
                    sendResource(exchange, "/samples/pacs002/" + name, "application/xml; charset=utf-8");
                } else {
                    sendError(exchange, 404, "No such sample.");
                }
            } else if (path.equals("/health")) {
                send(exchange, 200, "text/plain; charset=utf-8", "ok");
            } else if (path.equals("/api/validate") && method.equals("POST")) {
                validate(exchange);
            } else if (path.equals("/api/samples") && method.equals("GET")) {
                listSamples(exchange);
            } else if (path.startsWith("/api/samples/") && method.equals("GET")) {
                String name = path.substring("/api/samples/".length());
                if (SAMPLE_NAME.matcher(name).matches()) {
                    sendResource(exchange, "/samples/pacs008/" + name, "application/xml; charset=utf-8");
                } else {
                    sendError(exchange, 404, "No such sample.");
                }
            } else {
                sendError(exchange, 404, "Not found.");
            }
        } catch (RuntimeException e) {
            sendError(exchange, 500, "Something went wrong while validating. Please try again.");
        }
    }

    private void validate(HttpExchange exchange) throws IOException {
        byte[] body = readLimited(exchange.getRequestBody());
        if (body == null) {
            sendError(exchange, 413, "The message is larger than 1 MB.");
            return;
        }
        if (body.length == 0) {
            sendError(exchange, 400, "Paste a pacs.008 message first.");
            return;
        }
        ValidationReport report = validator.validate(body);
        send(exchange, 200, "application/json; charset=utf-8", ReportPrinter.json("pasted message", report));
    }

    private void explainStatus(HttpExchange exchange) throws IOException {
        byte[] body = readLimited(exchange.getRequestBody());
        if (body == null) {
            sendError(exchange, 413, "The message is larger than 1 MB.");
            return;
        }
        if (body.length == 0) {
            sendError(exchange, 400, "Paste a pacs.002 status report first.");
            return;
        }
        send(exchange, 200, "application/json; charset=utf-8", StatusExplainer.toJson(StatusExplainer.explain(body)));
    }

    private void listSamples(HttpExchange exchange) throws IOException {
        byte[] csv = resource("/samples/pacs008/expected.csv");
        if (csv == null) {
            sendError(exchange, 404, "Samples are not available.");
            return;
        }
        List<String> items = new ArrayList<>();
        String[] lines = new String(csv, StandardCharsets.UTF_8).split("\\R");
        for (int i = 1; i < lines.length; i++) {
            String[] parts = lines[i].split(",", -1);
            if (parts.length >= 2 && SAMPLE_NAME.matcher(parts[0].trim()).matches()) {
                items.add("{\"name\": " + ReportPrinter.quote(parts[0].trim())
                        + ", \"expected\": " + ReportPrinter.quote(parts[1].trim()) + "}");
            }
        }
        send(exchange, 200, "application/json; charset=utf-8", "[" + String.join(", ", items) + "]");
    }

    /** Reads the body, or returns null when it is larger than the limit. */
    private static byte[] readLimited(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_BODY_BYTES + 1);
        return data.length > MAX_BODY_BYTES ? null : data;
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = WebServer.class.getResourceAsStream(name)) {
            return in == null ? null : in.readAllBytes();
        }
    }

    private static void sendResource(HttpExchange exchange, String name, String type) throws IOException {
        byte[] content = resource(name);
        if (content == null) {
            sendError(exchange, 404, "Not found.");
        } else {
            send(exchange, 200, type, content);
        }
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        send(exchange, status, "application/json; charset=utf-8", "{\"error\": " + ReportPrinter.quote(message) + "}");
    }

    private static void send(HttpExchange exchange, int status, String type, String body) throws IOException {
        send(exchange, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", type);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Cache-Control", "no-store");
        headers.set("Content-Security-Policy",
                "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
