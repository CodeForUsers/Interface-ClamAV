package clamavgui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

final class LanguageStore {
    private static final String PROPERTY_KEY = "language";

    private final Path file;

    LanguageStore(Path file) {
        this.file = file;
    }

    static AppLanguage load() {
        try {
            return new LanguageStore(AppPaths.languageFile()).loadOrResolve(Locale.getDefault());
        } catch (IOException e) {
            throw new IllegalStateException(Messages.get("language.loadFailed"), e);
        }
    }

    static AppLanguage resolve(Locale system, String savedTag) {
        AppLanguage saved = AppLanguage.fromTag(savedTag);
        if (saved != null) {
            return saved;
        }
        String code = system.getLanguage();
        return switch (code) {
            case "es" -> AppLanguage.ES;
            case "en" -> AppLanguage.EN;
            case "de" -> AppLanguage.DE;
            case "sr" -> AppLanguage.SR_LATN;
            default -> AppLanguage.ES;
        };
    }

    AppLanguage loadOrResolve(Locale system) throws IOException {
        String savedTag = readSavedTag();
        return resolve(system, savedTag);
    }

    void save(AppLanguage language) {
        saveToFile(language);
    }

    private void saveToFile(AppLanguage language) {
        try {
            Files.createDirectories(file.getParent());
            Properties props = new Properties();
            props.setProperty(PROPERTY_KEY, language.tag());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                props.store(writer, "ClamAV GUI language");
            }
        } catch (IOException e) {
            throw new IllegalStateException(Messages.get("language.saveFailed"), e);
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