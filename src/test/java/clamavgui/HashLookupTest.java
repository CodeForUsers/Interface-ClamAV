package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HashLookupTest {
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/lookup/sha256/known", exchange -> {
            byte[] body = "{\"FileName\":\"known.bin\",\"source\":\"test\",\"hashlookup:trust\":80}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/lookup/sha256/missing", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        baseUrl = "http://127.0.0.1:" + port;
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void lookupReturnsKnownFileOnHit() {
        HashLookup lookup = new HashLookup(baseUrl);
        Optional<HashLookup.KnownFile> result = lookup.lookup("known");
        assertTrue(result.isPresent());
        HashLookup.KnownFile known = result.get();
        assertEquals("known.bin", known.fileName());
        assertEquals("test", known.source());
        assertEquals(80, known.trust());
    }

    @Test
    void lookupReturnsEmptyOn404() {
        HashLookup lookup = new HashLookup(baseUrl);
        assertTrue(lookup.lookup("missing").isEmpty());
    }
}