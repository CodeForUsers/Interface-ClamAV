package clamavgui;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class HashLookup {
    record KnownFile(String fileName, String source, int trust) {
    }

    private static final Pattern STRING_FIELD =
            Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern TRUST_FIELD =
            Pattern.compile("\"hashlookup:trust\"\\s*:\\s*(-?\\d+)");

    private final HttpClient client;
    private final String baseUrl;

    HashLookup() {
        this("https://hashlookup.circl.lu");
    }

    HashLookup(String baseUrl) {
        this(baseUrl, HttpClient.newHttpClient());
    }

    HashLookup(String baseUrl, HttpClient client) {
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.baseUrl = trimmed;
        this.client = client;
    }

    Optional<KnownFile> lookup(String sha256) {
        try {
            URI uri = URI.create(baseUrl + "/lookup/sha256/" + sha256);
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) {
                return Optional.empty();
            }
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return parseKnownFile(response.body());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static Optional<KnownFile> parseKnownFile(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        String fileName = null;
        String source = null;
        Matcher strings = STRING_FIELD.matcher(json);
        while (strings.find()) {
            String key = strings.group(1);
            String value = unescapeJson(strings.group(2));
            if ("FileName".equals(key)) {
                fileName = value;
            } else if ("source".equals(key)) {
                source = value;
            }
        }
        Matcher trustMatcher = TRUST_FIELD.matcher(json);
        if (fileName == null || source == null || !trustMatcher.find()) {
            return Optional.empty();
        }
        int trust;
        try {
            trust = Integer.parseInt(trustMatcher.group(1));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        return Optional.of(new KnownFile(fileName, source, trust));
    }

    private static String unescapeJson(String value) {
        return value.replace("\\\\", "\\").replace("\\\"", "\"");
    }
}