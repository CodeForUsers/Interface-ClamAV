package clamavgui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class PreferencesStore {
    private final Path file;

    PreferencesStore(Path file) {
        this.file = file;
    }

    static Preferences load() throws IOException {
        return new PreferencesStore(AppPaths.preferencesFile()).loadFromFile();
    }

    static void save(Preferences preferences) throws IOException {
        new PreferencesStore(AppPaths.preferencesFile()).saveToFile(preferences);
    }

    Preferences loadFromFile() throws IOException {
        if (!Files.exists(file)) {
            return defaults();
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        return new Preferences(
                props.getProperty("mode", "folder"),
                props.getProperty("target", ""),
                parseInt(props.getProperty("maxFileSizeMb"), 0),
                props.getProperty("action", "REPORT"),
                props.getProperty("exclusions", ""));
    }

    void saveToFile(Preferences preferences) throws IOException {
        Files.createDirectories(file.getParent());
        Properties props = new Properties();
        props.setProperty("mode", preferences.mode());
        props.setProperty("target", preferences.target());
        props.setProperty("maxFileSizeMb", Integer.toString(preferences.maxFileSizeMb()));
        props.setProperty("action", preferences.action());
        props.setProperty("exclusions", preferences.exclusions());
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            props.store(writer, "ClamAV GUI preferences");
        }
    }

    private static Preferences defaults() {
        return new Preferences("folder", "", 0, "REPORT", "");
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}