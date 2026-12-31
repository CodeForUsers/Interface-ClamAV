package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguageStoreTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void savedLanguageWinsOverSystemLocale(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("language.properties");
        LanguageStore store = new LanguageStore(file);
        store.save(AppLanguage.DE);
        assertEquals(AppLanguage.DE, store.loadOrResolve(Locale.forLanguageTag("es")));
    }

    @Test
    void systemGermanFrenchAndSerbianResolveAsSpecified() {
        assertEquals(AppLanguage.DE, LanguageStore.resolve(Locale.GERMAN, null));
        assertEquals(AppLanguage.ES, LanguageStore.resolve(Locale.FRENCH, null));
        assertEquals(AppLanguage.SR_LATN, LanguageStore.resolve(Locale.forLanguageTag("sr"), null));
        assertEquals(AppLanguage.SR_LATN, LanguageStore.resolve(Locale.forLanguageTag("sr-RS"), null));
    }
}