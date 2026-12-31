package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HomePanelTest {
    @BeforeEach
    void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @AfterEach
    void restoreSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void missingEngineShowsSentenceAndKeepsQuickAndFullDisabled() {
        HomePanel panel = new HomePanel();
        panel.showStatus(HomeStatus.missingEngine());

        assertEquals(Messages.get("home.engineMissing"), panel.engineText());
        assertFalse(panel.quickEnabled());
        assertFalse(panel.fullEnabled());
        assertTrue(panel.customEnabled());
    }

    @Test
    void languageRefreshUpdatesTheQuickScanButton() throws Exception {
        HomePanel panel = new HomePanel();
        assertEquals("Análisis rápido", panel.quickText());

        Messages.install(AppLanguage.EN);
        panel.refreshLanguage();

        assertEquals("Quick scan", panel.quickText());
    }

    @Test
    void needsAdminFirewallIsNotShownAsACleanEmptyState() {
        HomePanel panel = new HomePanel();
        panel.showStatus(new HomeStatus(
                true,
                HomeStatus.Signatures.current("30 dic 2026"),
                "2026-12-30T21:00:00",
                2,
                true,
                FirewallStatus.NEEDS_ADMIN));

        assertEquals(Messages.get("home.firewallNeedsAdmin"), panel.firewallText());
        assertFalse(panel.firewallText().equals(Messages.get("home.firewallReady")));
    }
}
