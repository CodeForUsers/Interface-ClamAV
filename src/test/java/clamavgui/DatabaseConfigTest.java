package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseConfigTest {
    @TempDir
    Path temp;

    private String previousHome;
    private String previousLocal;
    private String previousXdg;

    @AfterEach
    void restore() {
        restoreProperty("user.home", previousHome);
        restoreEnv("LOCALAPPDATA", previousLocal);
        restoreEnv("XDG_DATA_HOME", previousXdg);
    }

    @Test
    void createsConfigOnceAndDoesNotWriteTheExampleLock() throws Exception {
        previousHome = System.getProperty("user.home");
        previousLocal = System.getenv("LOCALAPPDATA");
        previousXdg = System.getenv("XDG_DATA_HOME");
        System.setProperty("user.home", temp.toString());

        Path config = DatabaseSetup.ensureConfig();
        String first = Files.readString(config);
        Files.writeString(config, first + "\n# keep\n");
        DatabaseSetup.ensureConfig();
        String second = Files.readString(config);

        assertTrue(first.contains("DatabaseMirror database.clamav.net"));
        assertTrue(first.contains("DatabaseDirectory"));
        assertFalse(first.lines().anyMatch(line -> line.trim().equals("Example")));
        assertTrue(second.contains("# keep"));
        assertTrue(Files.isDirectory(AppPaths.databaseDir()));
    }

    private static void restoreProperty(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private static void restoreEnv(String key, String value) {
        // Environment variables cannot be restored portably; the test only reads them.
    }
}
