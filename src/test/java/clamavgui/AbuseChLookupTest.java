package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AbuseChLookupTest {
    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger bazaarCalls = new AtomicInteger();
    private final AtomicInteger urlhausCalls = new AtomicInteger();
    private final List<String> bazaarKeys = new ArrayList<>();
    private volatile String bazaarBody = "{\"query_status\":\"hash_not_found\"}";
    private volatile String urlhausBody = "{\"query_status\":\"no_results\"}";

    @BeforeEach
    void startServer() throws Exception {
        Messages.install(AppLanguage.ES);
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/bazaar", exchange -> {
            bazaarCalls.incrementAndGet();
            bazaarKeys.add(exchange.getRequestHeaders().getFirst("Auth-Key"));
            exchange.getRequestBody().readAllBytes();
            reply(exchange, bazaarBody);
        });
        server.createContext("/urlhaus", exchange -> {
            urlhausCalls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            reply(exchange, urlhausBody);
        });
        server.createContext("/lookup/sha256/", exchange -> {
            byte[] body = "{\"FileName\":\"known.bin\",\"source\":\"test\",\"hashlookup:trust\":80}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void missingKeySkipsAbuseChAndKeepsCircl(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("sample.bin");
        Files.writeString(file, "sample");
        ThreatContext context = context("");
        assertEquals("Conocido: known.bin", context.describe(file));
        assertEquals(0, bazaarCalls.get());
        assertEquals(0, urlhausCalls.get());
    }

    @Test
    void knownHashShowsFamilyAndSignature(@TempDir Path temp) throws Exception {
        bazaarBody = "{\"query_status\":\"ok\",\"data\":[{\"signature\":\"ExampleFamily\"}]}";
        urlhausBody = "{\"query_status\":\"ok\",\"signature\":\"Heodo\"}";
        Path file = temp.resolve("sample.bin");
        Files.writeString(file, "sample");
        String text = context("secret-key").describe(file);
        assertTrue(text.contains("MalwareBazaar: ExampleFamily"));
        assertTrue(text.contains("URLhaus: Heodo"));
        assertTrue(text.contains("Conocido: known.bin"));
        assertEquals(List.of("secret-key"), bazaarKeys);
    }

    @Test
    void unknownHashDoesNotClaimTheFileIsClean(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("sample.bin");
        Files.writeString(file, "sample");
        String text = context("secret-key").describe(file);
        assertTrue(text.contains("Conocido: known.bin"));
        assertFalse(text.toLowerCase().contains("limpio"));
        assertFalse(text.contains("MalwareBazaar:"));
        assertFalse(text.contains("URLhaus:"));
    }

    @Test
    void rejectedKeyStopsAbuseChAndKeepsCircl(@TempDir Path temp) throws Exception {
        bazaarBody = "{\"query_status\":\"wrong_auth_key\"}";
        Path file = temp.resolve("sample.bin");
        Files.writeString(file, "sample");
        ThreatContext context = context("bad-key");
        assertEquals("Conocido: known.bin", context.describe(file));
        assertTrue(context.keyRejected());
        assertEquals(1, bazaarCalls.get());
        assertEquals(0, urlhausCalls.get());
        context.describe(file);
        assertEquals(1, bazaarCalls.get());
    }

    @Test
    void savedKeyStaysOutOfPublishedState(@TempDir Path temp) throws Exception {
        Path keyFile = temp.resolve("abusech.key");
        AbuseChKeyStore store = new AbuseChKeyStore(keyFile);
        store.save("secret-key");
        String state = AbuseChKeyStore.publicState(store, false);
        assertFalse(state.contains("secret-key"));
        assertTrue(state.contains("\"keySaved\":true"));
        assertEquals("secret-key", Files.readString(keyFile).trim());
    }

    @Test
    void quarantineCopyIsHashedWhenOriginalIsGone(@TempDir Path temp) throws Exception {
        Path stored = temp.resolve("quarantine.bin");
        Files.writeString(stored, "kept");
        Path missing = temp.resolve("missing.bin");
        assertEquals(stored, ThreatContext.readableFile(missing, stored));
    }

    private ThreatContext context(String key) {
        return new ThreatContext(
                new HashLookup(baseUrl),
                new AbuseChLookup(baseUrl + "/bazaar", baseUrl + "/urlhaus", () -> key));
    }

    private static void reply(com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
