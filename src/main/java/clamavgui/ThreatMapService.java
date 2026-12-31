package clamavgui;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

final class ThreatMapService {
    private static final Duration FRESH = Duration.ofMinutes(5);
    private static final String USER_AGENT = "ClamAV-GUI/3.6.0";

    private final HttpClient client;
    private final String mirageBase;
    private final String radarBase;
    private final Supplier<String> token;
    private final Path cacheFile;
    private Map<String, Object> current = emptyState();

    ThreatMapService(String mirageBase, String radarBase, Supplier<String> token, Path cacheFile) {
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        this.mirageBase = trim(mirageBase);
        this.radarBase = trim(radarBase);
        this.token = token;
        this.cacheFile = cacheFile;
        loadCache();
    }

    static ThreatMapService live() {
        return new ThreatMapService(
                "https://mirage.offseq.com",
                "https://api.cloudflare.com/client/v4",
                () -> new RadarTokenStore(AppPaths.radarTokenFile()).load(),
                AppPaths.threatMapFile());
    }

    synchronized Map<String, Object> current() {
        Map<String, Object> copy = new LinkedHashMap<>(current);
        copy.put("tokenSaved", !token.get().isBlank());
        return copy;
    }

    synchronized Map<String, Object> refresh(boolean force) {
        if (!force && isFresh(current)) {
            return current();
        }
        String savedToken = token.get();
        String notice = "";
        Map<String, Object> next = null;
        if (!savedToken.isBlank()) {
            Fetch radar = fetchRadar(savedToken);
            if (radar.state != null) {
                next = radar.state;
            } else if (radar.rejected) {
                notice = "token";
            }
        }
        if (next == null) {
            Fetch mirage = fetchMirage();
            if (mirage.state != null) {
                next = mirage.state;
                if ("token".equals(notice)) {
                    next.put("notice", "token");
                }
            }
        }
        if (next != null) {
            next.put("stale", false);
            if (!next.containsKey("notice")) {
                next.put("notice", notice);
            }
            next.put("fetchedAt", Instant.now().toString());
            current = next;
            saveCache();
            return current();
        }
        if (hasReading(current)) {
            current.put("stale", true);
            current.put("notice", "token".equals(notice) ? "token" : "stale");
            return current();
        }
        current = emptyState();
        current.put("notice", "token".equals(notice) ? "token" : "offline");
        current.put("tokenSaved", !savedToken.isBlank());
        return current();
    }

    private Fetch fetchMirage() {
        try {
            Map<String, Object> map = get(mirageBase + "/api/intel/map?days=1&limit=80", null);
            Map<String, Object> summary = get(mirageBase + "/api/intel/summary?days=1", null);
            Map<String, Object> countries = get(mirageBase + "/api/intel/top/countries?days=1&limit=5", null);
            List<Map<String, Object>> arcs = aggregateMirage(list(map.get("results")));
            if (arcs.isEmpty()) {
                return Fetch.failed(false);
            }
            Map<String, Object> state = emptyState();
            state.put("source", "mirage");
            state.put("updated", Instant.now().toString());
            state.put("events", number(Json.object(summary.get("totals")).get("events")));
            state.put("arcs", arcs);
            state.put("origins", mirageOrigins(list(countries.get("results"))));
            state.put("targets", List.of());
            return Fetch.ok(state);
        } catch (Rejected e) {
            return Fetch.failed(false);
        } catch (Exception e) {
            return Fetch.failed(false);
        }
    }

    private Fetch fetchRadar(String savedToken) {
        try {
            Map<String, Object> layer7 = get(
                    radarBase + "/radar/attacks/layer7/top/attacks?dateRange=1d&limit=12", savedToken);
            Map<String, Object> layer3 = get(
                    radarBase + "/radar/attacks/layer3/top/attacks?dateRange=1d&limit=12", savedToken);
            Map<String, Object> origins = get(
                    radarBase + "/radar/attacks/layer7/top/locations/origin?dateRange=1d&limit=5", savedToken);
            Map<String, Object> targets = get(
                    radarBase + "/radar/attacks/layer7/top/locations/target?dateRange=1d&limit=5", savedToken);
            List<Map<String, Object>> arcs = new ArrayList<>();
            arcs.addAll(radarArcs(layer7));
            arcs.addAll(radarArcs(layer3));
            arcs.sort(Comparator.comparingDouble((Map<String, Object> arc) -> number(arc.get("weight"))).reversed());
            if (arcs.size() > 16) {
                arcs = new ArrayList<>(arcs.subList(0, 16));
            }
            if (arcs.isEmpty()) {
                return Fetch.failed(false);
            }
            Map<String, Object> meta = Json.object(Json.object(layer7.get("result")).get("meta"));
            Map<String, Object> state = emptyState();
            state.put("source", "cloudflare");
            state.put("updated", Json.string(meta, "lastUpdated"));
            state.put("events", 0);
            state.put("arcs", arcs);
            state.put("origins", radarPlaces(origins, "originCountryAlpha2", "originCountryName"));
            state.put("targets", radarPlaces(targets, "targetCountryAlpha2", "targetCountryName"));
            return Fetch.ok(state);
        } catch (Rejected e) {
            return Fetch.failed(true);
        } catch (Exception e) {
            return Fetch.failed(false);
        }
    }

    private Map<String, Object> get(String url, String bearer) throws IOException, InterruptedException, Rejected {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(12))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .GET();
        if (bearer != null && !bearer.isBlank()) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new Rejected();
        }
        if (response.statusCode() != 200) {
            throw new IOException("status");
        }
        return Json.object(Json.parse(response.body()));
    }

    private static List<Map<String, Object>> aggregateMirage(List<Object> rows) {
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Object row : rows) {
            Map<String, Object> item = Json.object(row);
            String origin = Json.string(item, "country");
            String target = Json.string(item, "target_country");
            if (origin.isBlank() || target.isBlank()) {
                continue;
            }
            String key = origin + ">" + target;
            Map<String, Object> arc = grouped.get(key);
            if (arc == null) {
                arc = arc(origin, origin, target, target,
                        decimal(item.get("lat")), decimal(item.get("lon")),
                        decimal(item.get("target_lat")), decimal(item.get("target_lon")),
                        0);
                grouped.put(key, arc);
            }
            arc.put("weight", number(arc.get("weight")) + 1);
        }
        List<Map<String, Object>> arcs = new ArrayList<>(grouped.values());
        arcs.sort(Comparator.comparingDouble((Map<String, Object> arc) -> number(arc.get("weight"))).reversed());
        if (arcs.size() > 24) {
            return new ArrayList<>(arcs.subList(0, 24));
        }
        return arcs;
    }

    private static List<Map<String, Object>> radarArcs(Map<String, Object> payload) {
        List<Map<String, Object>> arcs = new ArrayList<>();
        Map<String, Object> result = Json.object(payload.get("result"));
        for (Object row : list(result.get("top_0"))) {
            Map<String, Object> item = Json.object(row);
            String origin = Json.string(item, "originCountryAlpha2");
            String target = Json.string(item, "targetCountryAlpha2");
            CountryCentroids.Point from = CountryCentroids.find(origin);
            CountryCentroids.Point to = CountryCentroids.find(target);
            if (from == null || to == null) {
                continue;
            }
            arcs.add(arc(
                    origin,
                    Json.string(item, "originCountryName"),
                    target,
                    Json.string(item, "targetCountryName"),
                    from.lat(),
                    from.lon(),
                    to.lat(),
                    to.lon(),
                    decimal(item.get("value"))));
        }
        return arcs;
    }

    private static List<Map<String, Object>> mirageOrigins(List<Object> rows) {
        List<Map<String, Object>> origins = new ArrayList<>();
        for (Object row : rows) {
            Map<String, Object> item = Json.object(row);
            String code = Json.string(item, "key");
            if (code.isBlank()) {
                continue;
            }
            Map<String, Object> place = new LinkedHashMap<>();
            place.put("code", code);
            place.put("name", code);
            place.put("value", number(item.get("hits")));
            origins.add(place);
        }
        return origins;
    }

    private static List<Map<String, Object>> radarPlaces(Map<String, Object> payload, String codeKey, String nameKey) {
        List<Map<String, Object>> places = new ArrayList<>();
        for (Object row : list(Json.object(payload.get("result")).get("top_0"))) {
            Map<String, Object> item = Json.object(row);
            Map<String, Object> place = new LinkedHashMap<>();
            place.put("code", Json.string(item, codeKey));
            place.put("name", Json.string(item, nameKey));
            place.put("value", decimal(item.get("value")));
            places.add(place);
        }
        return places;
    }

    private static Map<String, Object> arc(
            String origin, String originName, String target, String targetName,
            double originLat, double originLon, double targetLat, double targetLon, double weight) {
        Map<String, Object> arc = new LinkedHashMap<>();
        arc.put("origin", origin);
        arc.put("originName", originName.isBlank() ? origin : originName);
        arc.put("target", target);
        arc.put("targetName", targetName.isBlank() ? target : targetName);
        arc.put("originLat", originLat);
        arc.put("originLon", originLon);
        arc.put("targetLat", targetLat);
        arc.put("targetLon", targetLon);
        arc.put("weight", weight);
        return arc;
    }

    private void loadCache() {
        try {
            if (!Files.exists(cacheFile)) {
                return;
            }
            Map<String, Object> cached = Json.object(Json.parse(Files.readString(cacheFile, StandardCharsets.UTF_8)));
            if (hasReading(cached)) {
                current = cached;
            }
        } catch (Exception ignored) {
            // A broken cache is ignored and the next refresh replaces it.
        }
    }

    private void saveCache() {
        try {
            Files.createDirectories(cacheFile.getParent());
            Files.writeString(cacheFile, Json.stringify(current), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // The map can still be shown without saving the last reading.
        }
    }

    private static boolean isFresh(Map<String, Object> state) {
        if (!hasReading(state)) {
            return false;
        }
        String fetchedAt = Json.string(state, "fetchedAt");
        if (fetchedAt.isBlank()) {
            return false;
        }
        try {
            return Instant.parse(fetchedAt).isAfter(Instant.now().minus(FRESH));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean hasReading(Map<String, Object> state) {
        return state != null && !list(state.get("arcs")).isEmpty();
    }

    private static Map<String, Object> emptyState() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("source", "");
        state.put("updated", "");
        state.put("fetchedAt", "");
        state.put("stale", false);
        state.put("notice", "");
        state.put("events", 0);
        state.put("arcs", List.of());
        state.put("origins", List.of());
        state.put("targets", List.of());
        state.put("tokenSaved", false);
        return state;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        if (value instanceof List<?> items) {
            return (List<Object>) items;
        }
        return List.of();
    }

    private static double decimal(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null) {
            return 0;
        }
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double number(Object value) {
        return decimal(value);
    }

    private static String trim(String base) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private record Fetch(Map<String, Object> state, boolean rejected) {
        static Fetch ok(Map<String, Object> state) {
            return new Fetch(state, false);
        }

        static Fetch failed(boolean rejected) {
            return new Fetch(null, rejected);
        }
    }

    private static final class Rejected extends Exception {
    }
}
