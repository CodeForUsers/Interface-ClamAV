package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ScanSummaryTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void zeroScannedFilesIsNotReportedAsClean() {
        List<String> lines = List.of(
                "----------- SCAN SUMMARY -----------",
                "Scanned files: 0",
                "Infected files: 0");
        assertTrue(ScanSummary.noFilesScanned(lines));
        assertEquals("No se analizó ningún archivo", ScanSummary.finishedStatus(0, lines));
    }

    @Test
    void cleanScanWithFilesKeepsSinAmenazas() {
        List<String> lines = List.of("Scanned files: 3", "Infected files: 0");
        assertFalse(ScanSummary.noFilesScanned(lines));
        assertEquals("Sin amenazas", ScanSummary.finishedStatus(0, lines));
    }
}
