package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessagesTest {
    @Test
    void everyLanguageFileHasTheSameNonEmptyKeys() throws Exception {
        Messages.install(AppLanguage.ES);
        assertEquals("Idioma", Messages.get("settings.language"));
        Messages.assertCompleteCatalogs();
    }

    @Test
    void spanishCatalogKeepsCurrentUiSentences() throws Exception {
        Messages.install(AppLanguage.ES);
        assertEquals("Escanear", Messages.get("scan.start"));
        assertEquals("Falta la ruta tras --scan", Messages.get("cli.missingScanPath"));
        assertEquals("Sin amenazas", Messages.get("scan.clean"));
        assertEquals("No se analizó ningún archivo", Messages.get("scan.noFiles"));
    }

    @Test
    void catalogsStayAlignedAndTranslated() throws Exception {
        Messages.assertCompleteCatalogs();
        Messages.install(AppLanguage.EN);
        assertEquals("Scan", Messages.get("scan.start"));
        Messages.install(AppLanguage.DE);
        assertEquals("Prüfen", Messages.get("scan.start"));
        Messages.install(AppLanguage.SR_LATN);
        assertEquals("Skeniraj", Messages.get("scan.start"));
    }
}