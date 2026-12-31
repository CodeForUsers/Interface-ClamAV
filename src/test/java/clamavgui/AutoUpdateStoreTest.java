package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AutoUpdateStoreTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void missingPreferenceLoadsAsOn(@TempDir Path temp) throws Exception {
        AutoUpdateStore store = new AutoUpdateStore(temp.resolve("autoupdate.properties"));
        assertTrue(store.loadFromFile());
    }

    @Test
    void savingOffReloadsAsOff(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("autoupdate.properties");
        AutoUpdateStore store = new AutoUpdateStore(file);
        store.save(false);
        assertFalse(store.loadFromFile());
        assertFalse(new AutoUpdateStore(file).loadFromFile());
    }
}
