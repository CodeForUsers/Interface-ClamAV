package clamavgui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

final class Messages {
    private static Properties bundle = new Properties();
    private static AppLanguage current = AppLanguage.ES;

    private Messages() {
    }

    static void install(AppLanguage language) throws IOException {
        String path = "/clamavgui/messages_" + language.resourceSuffix() + ".properties";
        try (InputStream in = Messages.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing message bundle: " + path);
            }
            Properties loaded = new Properties();
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                loaded.load(reader);
            }
            bundle = loaded;
            current = language;
        }
    }

    static AppLanguage language() {
        return current;
    }

    static String get(String key) {
        String value = bundle.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing message key: " + key);
        }
        return value;
    }

    static String format(String key, Object... args) {
        String text = get(key);
        if (args == null) {
            return text;
        }
        for (int i = args.length - 1; i >= 0; i--) {
            text = text.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return text;
    }

    static Map<String, String> catalog() {
        Map<String, String> copy = new LinkedHashMap<>();
        for (String key : bundle.stringPropertyNames()) {
            copy.put(key, bundle.getProperty(key));
        }
        return copy;
    }

    static void assertCompleteCatalogs() throws IOException {
        Set<String> keys = null;
        for (AppLanguage language : AppLanguage.values()) {
            Properties props = loadCatalog(language);
            if (keys == null) {
                keys = props.stringPropertyNames();
                if (keys.isEmpty()) {
                    throw new IllegalStateException("Empty message catalog for " + language);
                }
            } else {
                Set<String> other = props.stringPropertyNames();
                if (!keys.equals(other)) {
                    throw new IllegalStateException("Message keys differ for " + language);
                }
            }
            for (String key : props.stringPropertyNames()) {
                String value = props.getProperty(key);
                if (value == null || value.isBlank()) {
                    throw new IllegalStateException("Empty message for " + language + ": " + key);
                }
            }
        }
    }

    private static Properties loadCatalog(AppLanguage language) throws IOException {
        String path = "/clamavgui/messages_" + language.resourceSuffix() + ".properties";
        try (InputStream in = Messages.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing message bundle: " + path);
            }
            Properties loaded = new Properties();
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                loaded.load(reader);
            }
            return loaded;
        }
    }
}