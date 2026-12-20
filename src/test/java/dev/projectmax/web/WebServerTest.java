package dev.projectmax.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebServerTest {

    private static WebServer server;
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    static void start() throws IOException {
        server = WebServer.start(0);
    }

    @AfterAll
    static void stop() {
        server.stop();
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, String body) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static URI uri(String path) {
        return URI.create("http://localhost:" + server.port() + path);
    }

    @Test
    void servesThePageAndHealth() throws Exception {
        assertEquals(200, get("/").statusCode());
        assertTrue(get("/").body().contains("Project Max"));
        assertEquals("ok", get("/health").body());
    }

    @Test
    void servesTheLearnPage() throws Exception {
        HttpResponse<String> response = get("/learn");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("How a payment really moves"));
    }

    @Test
    void validatesAPostedMessage() throws Exception {
        String xml = Files.readString(Path.of("samples", "pacs008", "err-jpy-decimals.xml"));

        HttpResponse<String> response = post("/api/validate", xml);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"valid\": false"));
        assertTrue(response.body().contains("AMT-001"));
    }

    @Test
    void explainsAPostedRejection() throws Exception {
        String xml = Files.readString(Path.of("samples", "pacs002", "rejected-rr03.xml"));

        HttpResponse<String> response = post("/api/explain-status", xml);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"code\": \"RR03\""));
        assertTrue(response.body().contains("MissingCreditorNameOrAddress"));
        assertEquals(200, get("/reject").statusCode());
        assertTrue(get("/api/reason-codes").body().contains("AC04"));
        assertEquals(200, get("/api/status-samples/rejected-ac01.xml").statusCode());
    }

    @Test
    void rejectsAnEmptyBody() throws Exception {
        assertEquals(400, post("/api/validate", "").statusCode());
    }

    @Test
    void listsAndServesSamples() throws Exception {
        assertTrue(get("/api/samples").body().contains("valid-basic.xml"));
        assertEquals(200, get("/api/samples/valid-basic.xml").statusCode());
        assertEquals(404, get("/api/samples/..%2Fpom.xml").statusCode());
    }
}
