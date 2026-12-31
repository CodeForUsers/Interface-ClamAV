package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SectionPanelsTest {
    @BeforeEach
    void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @AfterEach
    void restoreSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void languageRefreshUpdatesScanQuarantineProtectionAndSettingsLabels() throws Exception {
        ScanPanel scanPanel = new ScanPanel();
        QuarantinePanel quarantinePanel = new QuarantinePanel();
        ProtectionPanel protectionPanel = new ProtectionPanel();
        SettingsPanel settingsPanel = new SettingsPanel();

        assertEquals(Messages.get("scan.start"), scanPanel.scanButton.getText());
        assertEquals(Messages.get("button.restore"), quarantinePanel.quarantineRestoreButton.getText());
        assertEquals(Messages.get("button.watch"), protectionPanel.watchFolderButton.getText());
        assertEquals(Messages.get("button.update"), settingsPanel.updateButton.getText());

        Messages.install(AppLanguage.EN);
        scanPanel.refreshLanguage();
        quarantinePanel.refreshLanguage();
        protectionPanel.refreshLanguage();
        settingsPanel.refreshLanguage();

        assertEquals("Scan", scanPanel.scanButton.getText());
        assertEquals("File", scanPanel.threatTable.getColumnName(0));
        assertEquals("Restore", quarantinePanel.quarantineRestoreButton.getText());
        assertEquals("Original", quarantinePanel.quarantineTable.getColumnName(0));
        assertEquals("Watch folder", protectionPanel.watchFolderButton.getText());
        assertEquals("Update signatures", settingsPanel.updateButton.getText());
        assertEquals("Language", settingsPanel.languageLabel.getText());
        assertEquals("Theme", settingsPanel.themeLabel.getText());
        assertEquals("Update signatures automatically", settingsPanel.autoUpdateBox.getText());
    }

    @Test
    void scanLanguageRefreshKeepsTheSelectedThreatAction() throws Exception {
        ScanPanel scanPanel = new ScanPanel();
        scanPanel.actionBox.setSelectedIndex(1);
        Messages.install(AppLanguage.EN);
        scanPanel.refreshLanguage();
        assertEquals(1, scanPanel.actionBox.getSelectedIndex());
        assertEquals("Move to quarantine", scanPanel.actionBox.getItemAt(1));
    }
}
