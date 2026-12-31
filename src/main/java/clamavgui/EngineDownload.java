package clamavgui;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

final class EngineDownload {
    private EngineDownload() {
    }

    static void fetch(String url, Path destination, AtomicBoolean cancelled, IntConsumer progress)
            throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(10))
                .header("User-Agent", "ClamAV-GUI")
                .GET()
                .build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IOException("download");
        }
        long total = response.headers().firstValueAsLong("Content-Length").orElse(-1);
        Files.createDirectories(destination.getParent());
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            long received = 0;
            int read;
            while ((read = in.read(buffer)) >= 0) {
                if (cancelled.get()) {
                    throw new IOException("cancelled");
                }
                out.write(buffer, 0, read);
                received += read;
                if (total > 0 && progress != null) {
                    progress.accept((int) Math.min(100, received * 100 / total));
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(destination);
            throw e;
        }
    }
}
