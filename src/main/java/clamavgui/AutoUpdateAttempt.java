package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

final class AutoUpdateAttempt {
    private AutoUpdateAttempt() {
    }

    static LocalDate load(Path file) {
        if (file == null || !Files.exists(file)) {
            return null;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (text.isBlank()) {
                return null;
            }
            return LocalDate.parse(text);
        } catch (Exception e) {
            return null;
        }
    }

    static void record(Path file, LocalDate day) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, day.toString(), StandardCharsets.UTF_8);
    }
}
