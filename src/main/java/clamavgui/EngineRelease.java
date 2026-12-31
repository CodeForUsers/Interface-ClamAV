package clamavgui;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class EngineRelease {
    private final String version;
    private final Map<String, String> assets;

    EngineRelease(String version, Map<String, String> assets) {
        this.version = version;
        this.assets = assets;
    }

    String version() {
        return version;
    }

    String assetUrl(String name) {
        return assets.getOrDefault(name, "");
    }

    boolean newerThan(String installed) {
        return compare(version, installed) > 0;
    }

    static EngineRelease latest() throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/Cisco-Talos/clamav/releases/latest"))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ClamAV-GUI")
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("release");
        }
        return parse(response.body());
    }

    static EngineRelease parse(String json) {
        Map<String, Object> root = Json.object(Json.parse(json));
        String tag = Json.string(root, "tag_name");
        String version = tag.startsWith("clamav-") ? tag.substring("clamav-".length()) : tag;
        Map<String, String> assets = new LinkedHashMap<>();
        Object raw = root.get("assets");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                Map<String, Object> asset = Json.object(item);
                String name = Json.string(asset, "name");
                String url = Json.string(asset, "browser_download_url");
                if (!name.isBlank() && !url.isBlank()) {
                    assets.put(name, url);
                }
            }
        }
        return new EngineRelease(version, assets);
    }

    static int compare(String left, String right) {
        String[] a = parts(left);
        String[] b = parts(right);
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            int av = i < a.length ? number(a[i]) : 0;
            int bv = i < b.length ? number(b[i]) : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }
        return 0;
    }

    private static String[] parts(String version) {
        if (version == null || version.isBlank()) {
            return new String[0];
        }
        return version.trim().split("\\.");
    }

    private static int number(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9].*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
