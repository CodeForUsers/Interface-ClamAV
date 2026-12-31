package clamavgui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

enum AppTheme {
    LIGHT("light", "theme.light"),
    DARK("dark", "theme.dark"),
    SYSTEM("system", "theme.system");

    private final String tag;
    private final String labelKey;

    AppTheme(String tag, String labelKey) {
        this.tag = tag;
        this.labelKey = labelKey;
    }

    String tag() {
        return tag;
    }

    String labelKey() {
        return labelKey;
    }

    static AppTheme fromTag(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        String normalized = tag.trim().toLowerCase(Locale.ROOT);
        for (AppTheme theme : values()) {
            if (theme.tag.equals(normalized)) {
                return theme;
            }
        }
        return null;
    }
}

final class ThemeStore {
    private static final String PROPERTY_KEY = "theme";

    private final Path file;

    ThemeStore(Path file) {
        this.file = file;
    }

    static AppTheme load() {
        try {
            return new ThemeStore(AppPaths.themeFile()).loadOrDefault();
        } catch (IOException e) {
            return AppTheme.DARK;
        }
    }

    AppTheme loadOrLight() throws IOException {
        return loadOrDefault();
    }

    AppTheme loadOrDefault() throws IOException {
        AppTheme saved = AppTheme.fromTag(readSavedTag());
        return saved == null ? AppTheme.DARK : saved;
    }

    void save(AppTheme theme) {
        try {
            Files.createDirectories(file.getParent());
            Properties props = new Properties();
            props.setProperty(PROPERTY_KEY, theme.tag());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                props.store(writer, "ClamAV GUI theme");
            }
        } catch (IOException e) {
            throw new IllegalStateException(Messages.get("theme.saveFailed"), e);
        }
    }

    private String readSavedTag() throws IOException {
        if (!Files.exists(file)) {
            return null;
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        return props.getProperty(PROPERTY_KEY);
    }
}
