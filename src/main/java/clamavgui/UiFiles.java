package clamavgui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;

final class UiFiles {
    private static final String[] FILES = {"index.html", "app.css", "app.js", "logo.png", "earth.jpg", "earth-data.js"};

    private UiFiles() {
    }

    static Path extract() throws IOException {
        Path directory = AppPaths.dataDir().resolve("ui");
        Files.createDirectories(directory);
        for (String name : FILES) {
            if ("earth-data.js".equals(name)) {
                continue;
            }
            try (InputStream in = UiFiles.class.getResourceAsStream("/ui/" + name)) {
                if (in == null) {
                    throw new IOException("Missing UI file: " + name);
                }
                Files.copy(in, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        writeEarthData(directory);
        return directory.resolve("index.html");
    }

    static void writeEarthData(Path directory) throws IOException {
        byte[] image = Files.readAllBytes(directory.resolve("earth.jpg"));
        String script = "window.CLAMAV_EARTH=\"data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(image)
                + "\";\n";
        Files.writeString(directory.resolve("earth-data.js"), script, StandardCharsets.US_ASCII);
    }
}
