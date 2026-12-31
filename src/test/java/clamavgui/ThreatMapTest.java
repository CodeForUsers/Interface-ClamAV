package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThreatMapTest {
    @TempDir
    Path temp;

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> radarAuth = new AtomicReference<>("");
    private final AtomicInteger radarStatus = new AtomicInteger(200);
    private final AtomicInteger mirageHits = new AtomicInteger();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/intel/map", exchange -> {
            mirageHits.incrementAndGet();
            write(exchange, 200, """
                    {"results":[
                      {"lat":40.4,"lon":-3.7,"country":"ES","target_country":"US","target_lat":37.1,"target_lon":-95.7},
                      {"lat":40.4,"lon":-3.7,"country":"ES","target_country":"US","target_lat":37.1,"target_lon":-95.7},
                      {"lat":48.8,"lon":2.3,"country":"FR","target_country":"DE","target_lat":51.2,"target_lon":10.4}
                    ]}
                    """);
        });
        server.createContext("/api/intel/summary", exchange -> write(exchange, 200, """
                {"window_days":1,"totals":{"events":1840,"countries":12}}
                """));
        server.createContext("/api/intel/top/countries", exchange -> write(exchange, 200, """
                {"results":[{"key":"US","hits":900},{"key":"ES","hits":120}]}
                """));
        server.createContext("/radar/attacks/layer7/top/attacks", exchange -> {
            radarAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if (radarStatus.get() != 200) {
                write(exchange, radarStatus.get(), "{\"success\":false}");
                return;
            }
            write(exchange, 200, """
                    {"success":true,"result":{"meta":{"lastUpdated":"2026-12-31T20:00:00Z"},
                    "top_0":[{"originCountryAlpha2":"US","originCountryName":"United States",
                    "targetCountryAlpha2":"FR","targetCountryName":"France","value":"4.5"}]}}
                    """);
        });
        server.createContext("/radar/attacks/layer3/top/attacks", exchange -> {
            if (radarStatus.get() != 200) {
                write(exchange, radarStatus.get(), "{\"success\":false}");
                return;
            }
            write(exchange, 200, """
                    {"success":true,"result":{"meta":{"lastUpdated":"2026-12-31T20:00:00Z"},
                    "top_0":[{"originCountryAlpha2":"CN","originCountryName":"China",
                    "targetCountryAlpha2":"DE","targetCountryName":"Germany","value":"2.25"}]}}
                    """);
        });
        server.createContext("/radar/attacks/layer7/top/locations/origin", exchange -> {
            if (radarStatus.get() != 200) {
                write(exchange, radarStatus.get(), "{\"success\":false}");
                return;
            }
            write(exchange, 200, """
                    {"success":true,"result":{"top_0":[
                      {"originCountryAlpha2":"US","originCountryName":"United States","value":"18.2"}]}}
                    """);
        });
        server.createContext("/radar/attacks/layer7/top/locations/target", exchange -> {
            if (radarStatus.get() != 200) {
                write(exchange, radarStatus.get(), "{\"success\":false}");
                return;
            }
            write(exchange, 200, """
                    {"success":true,"result":{"top_0":[
                      {"targetCountryAlpha2":"FR","targetCountryName":"France","value":"9.1"}]}}
                    """);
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
    void mirageMapBecomesAggregatedArcsAndDailyTotal() {
        ThreatMapService service = service("");
        Map<String, Object> state = service.refresh(true);

        assertEquals("mirage", state.get("source"));
        assertEquals(1840, ((Number) state.get("events")).intValue());
        assertEquals(Boolean.FALSE, state.get("tokenSaved"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> arcs = (List<Map<String, Object>>) state.get("arcs");
        assertEquals(2, arcs.size());
        Map<String, Object> spain = arcs.stream()
                .filter(arc -> "ES".equals(arc.get("origin")))
                .findFirst()
                .orElseThrow();
        assertEquals("US", spain.get("target"));
        assertEquals(2, ((Number) spain.get("weight")).intValue());
        assertFalse(String.valueOf(state).contains("secret-token"));
    }

    @Test
    void missingTokenUsesMirage() {
        ThreatMapService service = service("");
        assertEquals("mirage", service.refresh(true).get("source"));
        assertTrue(mirageHits.get() > 0);
    }

    @Test
    void savedTokenUsesRadarPercentagesAndCountryCenters() {
        ThreatMapService service = service("secret-token");
        Map<String, Object> state = service.refresh(true);

        assertEquals("cloudflare", state.get("source"));
        assertEquals("Bearer secret-token", radarAuth.get());
        assertEquals(Boolean.TRUE, state.get("tokenSaved"));
        assertEquals("2026-12-31T20:00:00Z", state.get("updated"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> arcs = (List<Map<String, Object>>) state.get("arcs");
        assertEquals(2, arcs.size());
        Map<String, Object> first = arcs.get(0);
        assertEquals("US", first.get("origin"));
        assertEquals("FR", first.get("target"));
        assertEquals(4.5, ((Number) first.get("weight")).doubleValue(), 0.001);
        assertTrue(((Number) first.get("originLat")).doubleValue() > 20);
        assertFalse(Json.stringify(state).contains("secret-token"));
    }

    @Test
    void rejectedRadarTokenFallsBackToMirage() {
        radarStatus.set(401);
        ThreatMapService service = service("secret-token");
        Map<String, Object> state = service.refresh(true);

        assertEquals("mirage", state.get("source"));
        assertEquals("token", state.get("notice"));
        assertTrue(mirageHits.get() > 0);
        assertFalse(Json.stringify(state).contains("secret-token"));
    }

    @Test
    void failedRefreshKeepsTheLastGoodReading() throws Exception {
        ThreatMapService service = service("");
        Map<String, Object> first = service.refresh(true);
        assertEquals("mirage", first.get("source"));

        server.stop(0);
        server = null;
        Map<String, Object> second = service.refresh(true);

        assertEquals("mirage", second.get("source"));
        assertEquals(Boolean.TRUE, second.get("stale"));
        assertEquals(1840, ((Number) second.get("events")).intValue());
        assertTrue(Files.readString(temp.resolve("threat-map.json")).contains("mirage"));
        assertFalse(Files.readString(temp.resolve("threat-map.json")).contains("secret-token"));
    }

    private ThreatMapService service(String token) {
        return new ThreatMapService(
                baseUrl,
                baseUrl,
                () -> token,
                temp.resolve("threat-map.json"));
    }

    private static void write(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
