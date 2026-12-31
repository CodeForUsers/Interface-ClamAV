package clamavgui;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

enum AppSection {
    HOME,
    SCAN,
    QUARANTINE,
    PORTS,
    PROTECTION,
    SETTINGS;

    static List<String> ids() {
        return Arrays.stream(values()).map(AppSection::id).toList();
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    String titleKey() {
        return "section." + id();
    }
}
