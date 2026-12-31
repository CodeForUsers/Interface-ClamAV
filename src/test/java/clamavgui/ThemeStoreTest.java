package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemeStoreTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void savingAndLoadingDarkAndSystem(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("theme.properties");
        ThemeStore store = new ThemeStore(file);
        store.save(AppTheme.DARK);
        assertEquals(AppTheme.DARK, store.loadOrDefault());
        store.save(AppTheme.SYSTEM);
        assertEquals(AppTheme.SYSTEM, store.loadOrDefault());
        store.save(AppTheme.LIGHT);
        assertEquals(AppTheme.LIGHT, store.loadOrDefault());
    }

    @Test
    void missingFileLoadsDark(@TempDir Path temp) throws Exception {
        ThemeStore store = new ThemeStore(temp.resolve("theme.properties"));
        assertEquals(AppTheme.DARK, store.loadOrDefault());
    }

    @Test
    void unknownValueLoadsDark(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("theme.properties");
        Files.writeString(file, "theme=neon\n", StandardCharsets.UTF_8);
        ThemeStore store = new ThemeStore(file);
        assertEquals(AppTheme.DARK, store.loadOrDefault());
    }
}
