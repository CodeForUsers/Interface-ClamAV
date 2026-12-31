package clamavgui;

import java.nio.file.Path;

final class AppPaths {
    private AppPaths() {
    }

    static Path dataDir() {
        String os = System.getProperty("os.name", "").toLowerCase();
        Path home = Path.of(System.getProperty("user.home"));
        if (os.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            Path base = local == null || local.isBlank() ? home.resolve("AppData").resolve("Local") : Path.of(local);
            return base.resolve("ClamAV GUI");
        }
        if (os.contains("mac")) {
            return home.resolve("Library").resolve("Application Support").resolve("ClamAV GUI");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        Path base = xdg == null || xdg.isBlank() ? home.resolve(".local").resolve("share") : Path.of(xdg);
        return base.resolve("clamav-gui");
    }

    static Path databaseDir() {
        return dataDir().resolve("database");
    }

    static Path rulesDir() {
        return dataDir().resolve("rules");
    }

    static Path configFile() {
        return dataDir().resolve("freshclam.conf");
    }

    static Path logFile() {
        return dataDir().resolve("last-scan.log");
    }

    static Path quarantineDir() {
        return dataDir().resolve("quarantine");
    }

    static Path preferencesFile() {
        return dataDir().resolve("preferences.properties");
    }

    static Path languageFile() {
        return dataDir().resolve("language.properties");
    }

    static Path themeFile() {
        return dataDir().resolve("theme.properties");
    }

    static Path historyFile() {
        return dataDir().resolve("history.jsonl");
    }

    static Path historyDir() {
        return dataDir().resolve("history");
    }

    static Path scheduleFile() {
        return dataDir().resolve("schedule.properties");
    }

    static Path autoUpdateFile() {
        return dataDir().resolve("autoupdate.properties");
    }

    static Path autoUpdateAttemptFile() {
        return dataDir().resolve("autoupdate-attempt.txt");
    }

    static Path scheduledClaimsDir() {
        return dataDir().resolve("scheduled-claims");
    }

    static Path unofficialDir() {
        return dataDir().resolve("unofficial");
    }

    static Path fangfrischConfig() {
        return dataDir().resolve("fangfrisch.conf");
    }

    static Path pfAnchorFile() {
        return dataDir().resolve("clamav-gui-pf.conf");
    }

    static Path radarTokenFile() {
        return dataDir().resolve("radar.token");
    }

    static Path abuseChKeyFile() {
        return dataDir().resolve("abusech.key");
    }

    static Path threatMapFile() {
        return dataDir().resolve("threat-map.json");
    }

    static Path engineDir() {
        return dataDir().resolve("engine");
    }

    static Path engineWizardFile() {
        return dataDir().resolve("engine-wizard.properties");
    }
}
