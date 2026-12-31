package clamavgui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class AutoUpdateStore {
    private static final String PROPERTY_KEY = "autoUpdate";

    private final Path file;

    AutoUpdateStore(Path file) {
        this.file = file;
    }

    static boolean load() {
        try {
            return new AutoUpdateStore(AppPaths.autoUpdateFile()).loadFromFile();
        } catch (IOException e) {
            return true;
        }
    }

    boolean loadFromFile() throws IOException {
        if (!Files.exists(file)) {
            return true;
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        String value = props.getProperty(PROPERTY_KEY);
        if (value == null || value.isBlank()) {
            return true;
        }
        return Boolean.parseBoolean(value.trim());
    }

    void save(boolean enabled) {
        try {
            saveToFile(enabled);
        } catch (IOException e) {
            throw new IllegalStateException(Messages.get("settings.autoUpdateSaveFailed"), e);
        }
    }

    private void saveToFile(boolean enabled) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Properties props = new Properties();
        props.setProperty(PROPERTY_KEY, Boolean.toString(enabled));
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            props.store(writer, "ClamAV GUI automatic signature updates");
        }
    }
}
