package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreferencesStoreTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void savesAndReloadsTargetContainingSpaces(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("preferences.properties");
        PreferencesStore store = new PreferencesStore(file);
        Preferences saved = new Preferences("folder", "/tmp/clamav gui scan", 100, "REPORT", "dir:/tmp\n*.tmp");
        store.saveToFile(saved);

        Preferences loaded = store.loadFromFile();
        assertEquals("folder", loaded.mode());
        assertEquals("/tmp/clamav gui scan", loaded.target());
        assertEquals(100, loaded.maxFileSizeMb());
        assertEquals("REPORT", loaded.action());
        assertEquals("dir:/tmp\n*.tmp", loaded.exclusions());
    }

    @Test
    void savesAndReloadsDriveTarget(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("preferences.properties");
        PreferencesStore store = new PreferencesStore(file);
        Preferences saved = new Preferences("drive", "/", 50, "QUARANTINE", "");
        store.saveToFile(saved);

        Preferences loaded = store.loadFromFile();
        assertEquals("drive", loaded.mode());
        assertEquals("/", loaded.target());
        assertEquals(50, loaded.maxFileSizeMb());
        assertEquals("QUARANTINE", loaded.action());
    }

    @Test
    void driveTargetUsesDriveBoxNotPlaceholderField() {
        assertEquals(
                "/Volumes/Data",
                PreferenceTargets.forSave("drive", "Ninguna carpeta elegida", "/Volumes/Data", false));
    }

    @Test
    void driveTargetUsesFieldWhenDroppedPathsAreActive() {
        assertEquals(
                "/Volumes/Data/Users/david",
                PreferenceTargets.forSave(
                        "drive", "/Volumes/Data/Users/david", "/", true));
    }
}