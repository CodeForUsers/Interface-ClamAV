package clamavgui;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

final class AbuseChLookup {
    record Findings(String bazaar, String urlhaus, boolean keyRejected) {
    }

    private static final Set<String> REJECTED = Set.of(
            "no_auth_key", "wrong_auth_key", "missing_auth_key", "unauthorized", "not_authorized", "account_suspended");

    private final HttpClient client;
    private final String bazaarUrl;
    private final String urlhausUrl;
    private final Supplier<String> key;
    private boolean keyRejected;

    AbuseChLookup(String bazaarUrl, String urlhausUrl, Supplier<String> key) {
        this(bazaarUrl, urlhausUrl, key, HttpClient.newHttpClient());
    }

    AbuseChLookup(String bazaarUrl, String urlhausUrl, Supplier<String> key, HttpClient client) {
        this.bazaarUrl = bazaarUrl;
        this.urlhausUrl = urlhausUrl;
        this.key = key;
        this.client = client;
    }

    boolean keyRejected() {
        return keyRejected;
    }

    Findings lookup(String sha256) {
        String auth = key.get();
        if (auth == null || auth.isBlank() || keyRejected) {
            return new Findings(null, null, keyRejected);
        }
        String bazaar = queryBazaar(auth, sha256);
        if (keyRejected) {
            return new Findings(null, null, true);
        }
        String urlhaus = queryUrlhaus(auth, sha256);
        return new Findings(bazaar, urlhaus, keyRejected);
    }

    private String queryBazaar(String auth, String sha256) {
        Map<String, Object> body = post(bazaarUrl, auth, "query=get_info&hash=" + encode(sha256));
        if (body == null) {
            return null;
        }
        String status = Json.string(body, "query_status");
        if (REJECTED.contains(status)) {
            keyRejected = true;
            return null;
        }
        if (!"ok".equals(status)) {
            return null;
        }
        Object data = body.get("data");
        if (data instanceof List<?> list && !list.isEmpty()) {
            String signature = Json.string(Json.object(list.get(0)), "signature").trim();
            return signature.isEmpty() ? "" : signature;
        }
        return "";
    }

    private String queryUrlhaus(String auth, String sha256) {
        Map<String, Object> body = post(urlhausUrl, auth, "sha256_hash=" + encode(sha256));
        if (body == null) {
            return null;
        }
        String status = Json.string(body, "query_status");
        if (REJECTED.contains(status)) {
            keyRejected = true;
            return null;
        }
        if (!"ok".equals(status)) {
            return null;
        }
        String signature = Json.string(body, "signature").trim();
        return signature.isEmpty() ? "" : signature;
    }

    private Map<String, Object> post(String url, String auth, String form) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("Auth-Key", auth)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                keyRejected = true;
                return null;
            }
            if (response.statusCode() != 200) {
                return null;
            }
            return Json.object(Json.parse(response.body()));
        } catch (Exception e) {
            return null;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
