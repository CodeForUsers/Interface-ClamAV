package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScanPresetsTest {
    @TempDir
    Path home;

    @Test
    void quickScanUsesExistingDownloadsAndDesktopUnderTheGivenHome() throws Exception {
        Path downloads = Files.createDirectory(home.resolve("Downloads"));
        Path desktop = Files.createDirectory(home.resolve("Desktop"));

        assertEquals(List.of(downloads, desktop), ScanPresets.quickTargets(home));
    }

    @Test
    void quickScanSkipsMissingFolders() throws Exception {
        Path desktop = Files.createDirectory(home.resolve("Desktop"));

        assertEquals(List.of(desktop), ScanPresets.quickTargets(home));
    }

    @Test
    void quickScanIsEmptyWhenNeitherFolderExists() {
        assertTrue(ScanPresets.quickTargets(home).isEmpty());
    }

    @Test
    void fullScanUsesTheGivenHomeFolder() {
        assertEquals(List.of(home), ScanPresets.fullTargets(home));
    }

    @Test
    void historyLabelUsesTheScannedQuickAndFullPaths() throws Exception {
        Path downloads = Files.createDirectory(home.resolve("Downloads"));
        Path desktop = Files.createDirectory(home.resolve("Desktop"));

        assertEquals(
                downloads + ", " + desktop,
                ScanPresets.historyLabel(ScanPresets.quickTargets(home)));
        assertEquals(home.toString(), ScanPresets.historyLabel(ScanPresets.fullTargets(home)));
    }
}
