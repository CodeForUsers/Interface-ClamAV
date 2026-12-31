package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScanHistoryTest {
    @Test
    void appends31RecordsAndKeepsNewest30(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        ScanHistory history = new ScanHistory(file);

        for (int i = 0; i < 31; i++) {
            history.appendRecord(new ScanRecord(
                    "2026-12-30T19:" + (i < 10 ? "0" : "") + i + ":00",
                    "/target/" + i,
                    0,
                    0,
                    "history/log-" + i + ".log",
                    "scan"));
        }

        var records = history.listRecords();
        assertEquals(30, records.size());
        assertEquals("/target/30", records.get(0).targets());
        assertEquals("/target/1", records.get(29).targets());
    }

    @Test
    void persistsFailedRunWithNonZeroExitCode(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        ScanHistory history = new ScanHistory(file);
        history.appendRecord(new ScanRecord(
                "2026-12-30T20:00:00",
                "/tmp",
                -1,
                0,
                "history/20261230-200000.log",
                "scan"));

        ScanRecord record = history.listRecords().getFirst();
        assertEquals(-1, record.exitCode());
        assertEquals(0, record.threats());
    }

    @Test
    void lastScanStaysTheEarlierScanAfterALaterSignatureUpdate(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        ScanHistory history = new ScanHistory(file);
        history.appendRecord(new ScanRecord(
                "2026-12-30T21:00:00",
                "/tmp/docs",
                0,
                1,
                "history/scan.log",
                "scan"));
        history.appendRecord(new ScanRecord(
                "2026-12-30T21:05:00",
                "Signature update",
                0,
                0,
                "history/update.log",
                "update"));

        ScanRecord lastScan = history.lastScanRecord();
        assertEquals("/tmp/docs", lastScan.targets());
        assertEquals("2026-12-30T21:00:00", lastScan.startedAt());
        assertEquals("scan", lastScan.kind());
        assertEquals("update", history.listRecords().getFirst().kind());
    }

    @Test
    void lastScanIsMissingWhenHistoryHasNoScan(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        ScanHistory history = new ScanHistory(file);
        history.appendRecord(new ScanRecord(
                "2026-12-30T21:05:00",
                "Signature update",
                0,
                0,
                "history/update.log",
                "update"));
        history.appendRecord(new ScanRecord(
                "2026-12-30T21:06:00",
                "/tmp",
                0,
                0,
                "history/host.log",
                "hostcheck"));

        assertNull(history.lastScanRecord());
    }

    @Test
    void readsOldHistoryLinesThatHaveNoKind(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        Files.writeString(
                file,
                "{\"startedAt\":\"2026-12-30T19:00:00\",\"targets\":\"/tmp/docs\","
                        + "\"exitCode\":0,\"threats\":2,\"logFile\":\"history/old.log\"}\n",
                StandardCharsets.UTF_8);

        ScanHistory history = new ScanHistory(file);
        ScanRecord record = history.listRecords().getFirst();
        assertEquals("2026-12-30T19:00:00", record.startedAt());
        assertEquals("/tmp/docs", record.targets());
        assertEquals(0, record.exitCode());
        assertEquals(2, record.threats());
        assertEquals("history/old.log", record.logFile());
        assertTrue(record.kind() == null || record.kind().isBlank());
        assertEquals("/tmp/docs", history.lastScanRecord().targets());
    }

    @Test
    void oldSignatureUpdateWithoutKindIsNotTreatedAsAScan(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("history.jsonl");
        Files.writeString(
                file,
                "{\"startedAt\":\"2026-12-30T19:00:00\",\"targets\":\"/tmp/docs\","
                        + "\"exitCode\":0,\"threats\":0,\"logFile\":\"history/old-scan.log\"}\n"
                        + "{\"startedAt\":\"2026-12-30T19:10:00\",\"targets\":\"Actualización de firmas\","
                        + "\"exitCode\":0,\"threats\":0,\"logFile\":\"history/old-update.log\"}\n",
                StandardCharsets.UTF_8);

        ScanHistory history = new ScanHistory(file);
        assertEquals("/tmp/docs", history.lastScanRecord().targets());
        assertEquals("Actualización de firmas", history.listRecords().getFirst().targets());
    }
}