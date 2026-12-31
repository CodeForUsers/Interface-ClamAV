package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClamCommandsTest {
    @TempDir
    Path temp;

    @Test
    void reportScanPrintsOnlyInfectedFiles() throws Exception {
        Path folder = Files.createDirectory(temp.resolve("docs folder"));
        Path db = Files.createDirectory(temp.resolve("database"));
        ScanRequest request = new ScanRequest(
                List.of(folder), db, 40, ThreatAction.REPORT, null, List.of(), List.of(), null, null);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertTrue(command.contains("--infected"));
        assertTrue(command.contains("--fail-if-cvd-older-than=7"));
        assertTrue(command.contains("--recursive"));
        assertTrue(command.contains("--max-filesize=40M"));
        assertFalse(command.contains("--remove"));
        assertFalse(command.stream().anyMatch(part -> part.startsWith("--move=")));
        assertEquals("--", command.get(command.size() - 2));
        assertEquals(folder.toAbsolutePath().toString(), command.get(command.size() - 1));
    }

    @Test
    void quarantineScanMovesIntoTheSessionDirectory() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path quarantine = temp.resolve("quarantine");
        ScanRequest request = new ScanRequest(
                List.of(file), null, 0, ThreatAction.QUARANTINE, quarantine, List.of(), List.of(), null, null);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertTrue(command.contains("--move=" + quarantine.toAbsolutePath()));
        assertFalse(command.contains("--remove"));
        assertFalse(command.contains("--recursive"));
    }

    @Test
    void scanPassesFileAndDirectoryExclusions() throws Exception {
        Path folder = Files.createDirectory(temp.resolve("project"));
        ScanRequest request = new ScanRequest(
                List.of(folder),
                null,
                0,
                ThreatAction.REPORT,
                null,
                List.of("\\.tmp$"),
                List.of("(^|/)node_modules(/|$)"),
                null,
                null);
        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertTrue(command.contains("--exclude=\\.tmp$"));
        assertTrue(command.contains("--exclude-dir=(^|/)node_modules(/|$)"));
        assertAppDataExclusions(command);
    }

    @Test
    void scanAlwaysExcludesApplicationDataDirectories() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        ScanRequest request = new ScanRequest(
                List.of(file), null, 0, ThreatAction.REPORT, null, List.of(), List.of(), null, null);
        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);
        assertAppDataExclusions(command);
        List<String> clamd = ClamCommands.clamdScan(temp.resolve("clamdscan"), List.of(file));
        assertFalse(clamd.stream().anyMatch(part -> part.startsWith("--exclude-dir=")));
    }

    private static void assertAppDataExclusions(List<String> command) {
        for (String pattern : AppDataExclusions.directoryPatterns()) {
            assertTrue(command.contains("--exclude-dir=" + pattern), pattern);
        }
        assertTrue(command.stream().anyMatch(part -> part.contains("quarantine") && part.startsWith("--exclude-dir=^")));
        assertTrue(command.stream().anyMatch(part -> part.contains("rules") && part.startsWith("--exclude-dir=^")));
        assertTrue(command.stream().anyMatch(part -> part.contains("unofficial") && part.startsWith("--exclude-dir=^")));
        assertTrue(command.stream().anyMatch(part -> part.contains("database") && part.startsWith("--exclude-dir=^")));
        assertTrue(command.stream().anyMatch(part -> part.contains("history") && part.startsWith("--exclude-dir=^")));
    }

    @Test
    void zeroLimitLeavesClamAvDefaultAndFileScanIsNotRecursive() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        ScanRequest request = new ScanRequest(
                List.of(file), null, 0, ThreatAction.REPORT, null, List.of(), List.of(), null, null);
        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertFalse(command.contains("--recursive"));
        assertFalse(command.stream().anyMatch(part -> part.startsWith("--max-filesize=")));
        assertFalse(command.contains("--remove"));
        assertFalse(command.stream().anyMatch(part -> part.startsWith("--database=")));
    }

    @Test
    void versionIncludesDatabaseDirectoryWhenPresent() throws Exception {
        Path db = Files.createDirectory(temp.resolve("database"));
        List<String> command = ClamCommands.version(temp.resolve("clamscan"), db);
        assertEquals("--version", command.get(1));
        assertEquals("--database=" + db.toAbsolutePath(), command.get(2));
    }

    @Test
    void updateUsesTheGeneratedConfigFile() {
        Path config = temp.resolve("freshclam.conf");
        List<String> command = ClamCommands.update(temp.resolve("freshclam"), config);
        assertEquals("--config-file=" + config.toAbsolutePath(), command.get(1));
        assertEquals("--stdout", command.get(2));
    }

    @Test
    void fangfrischUpdateUsesSeparateConfigArgument() {
        Path config = temp.resolve("fangfrisch.conf");
        List<String> command = ClamCommands.fangfrischUpdate(temp.resolve("fangfrisch"), config);
        assertEquals(temp.resolve("fangfrisch").toString(), command.get(0));
        assertEquals("--conf", command.get(1));
        assertEquals(config.toAbsolutePath().toString(), command.get(2));
        assertEquals("refresh", command.get(3));
    }

    @Test
    void fangfrischInitdbUsesConfAndInitdbAction() {
        Path config = temp.resolve("fangfrisch.conf");
        List<String> command = ClamCommands.fangfrischInitdb(temp.resolve("fangfrisch"), config);
        assertEquals(temp.resolve("fangfrisch").toString(), command.get(0));
        assertEquals("--conf", command.get(1));
        assertEquals(config.toAbsolutePath().toString(), command.get(2));
        assertEquals("initdb", command.get(3));
    }

    @Test
    void fangfrischUpdateStepsRunInitdbBeforeRefreshWhenMetadataMissing() {
        Path fangfrisch = temp.resolve("fangfrisch");
        Path config = temp.resolve("fangfrisch.conf");
        Path sqlite = temp.resolve("fangfrisch.sqlite");
        List<List<String>> steps = ClamCommands.fangfrischUpdateSteps(fangfrisch, config, sqlite);
        assertEquals(2, steps.size());
        assertEquals("initdb", steps.get(0).get(3));
        assertEquals("--conf", steps.get(0).get(1));
        assertEquals("refresh", steps.get(1).get(3));
        assertEquals("--conf", steps.get(1).get(1));
    }

    @Test
    void fangfrischUpdateStepsSkipsInitdbWhenMetadataExists() throws Exception {
        Path fangfrisch = temp.resolve("fangfrisch");
        Path config = temp.resolve("fangfrisch.conf");
        Path sqlite = Files.writeString(temp.resolve("fangfrisch.sqlite"), "");
        List<List<String>> steps = ClamCommands.fangfrischUpdateSteps(fangfrisch, config, sqlite);
        assertEquals(1, steps.size());
        assertEquals("refresh", steps.get(0).get(3));
    }

    @Test
    void windowScanUsesClamdOnlyForReportAction() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path quarantine = temp.resolve("quarantine");
        Path clamscan = temp.resolve("clamscan");
        Path clamdscan = temp.resolve("clamdscan");
        ScanRequest report = new ScanRequest(
                List.of(file), null, 0, ThreatAction.REPORT, null, List.of(), List.of(), null, null);
        ScanRequest delete = new ScanRequest(
                List.of(file), null, 0, ThreatAction.DELETE, null, List.of(), List.of(), null, null);
        ScanRequest quarantineRequest = new ScanRequest(
                List.of(file), null, 0, ThreatAction.QUARANTINE, quarantine, List.of(), List.of(), null, null);

        List<String> reportCommand = ClamCommands.windowScan(clamscan, clamdscan, true, report);
        assertEquals(clamdscan.toString(), reportCommand.get(0));

        List<String> deleteCommand = ClamCommands.windowScan(clamscan, clamdscan, true, delete);
        assertEquals(clamscan.toString(), deleteCommand.get(0));
        assertTrue(deleteCommand.contains("--remove"));

        List<String> quarantineCommand = ClamCommands.windowScan(clamscan, clamdscan, true, quarantineRequest);
        assertEquals(clamscan.toString(), quarantineCommand.get(0));
        assertTrue(quarantineCommand.stream().anyMatch(part -> part.startsWith("--move=")));
    }

    @Test
    void clamdScanStillSeparatesOptionsFromTargets() throws Exception {
        Path target = Files.writeString(temp.resolve("sample.txt"), "ok");
        List<String> command = ClamCommands.clamdScan(temp.resolve("clamdscan"), List.of(target));
        assertEquals(temp.resolve("clamdscan").toString(), command.get(0));
        assertEquals("--", command.get(command.size() - 2));
        assertEquals(target.toAbsolutePath().toString(), command.get(command.size() - 1));
    }

    @Test
    void scanAddsRulesDatabaseAfterOfficialDatabaseWhenPresent() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path db = Files.createDirectory(temp.resolve("database"));
        Path rules = Files.createDirectories(temp.resolve("rules"));
        Files.writeString(rules.resolve("local.yar"), "rule local { condition: false }");
        ScanRequest request = new ScanRequest(
                List.of(file), db, 0, ThreatAction.REPORT, null, List.of(), List.of(), rules, null);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        int officialIndex = command.indexOf("--database=" + db.toAbsolutePath());
        int rulesIndex = command.indexOf("--database=" + rules.toAbsolutePath());
        assertTrue(officialIndex >= 0);
        assertTrue(rulesIndex > officialIndex);
    }

    @Test
    void scanOmitsRulesDatabaseWhenDirectoryHasNoYaraFiles() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path db = Files.createDirectory(temp.resolve("database"));
        Path rules = Files.createDirectories(temp.resolve("rules"));
        Files.writeString(rules.resolve("notes.txt"), "no");
        ScanRequest request = new ScanRequest(
                List.of(file), db, 0, ThreatAction.REPORT, null, List.of(), List.of(), rules, null);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertEquals(1, command.stream().filter(part -> part.startsWith("--database=")).count());
        assertTrue(command.contains("--database=" + db.toAbsolutePath()));
    }

    @Test
    void scanAcceptsSeveralTargetsAfterTheSeparator() throws Exception {
        Path first = Files.writeString(temp.resolve("a.txt"), "a");
        Path second = Files.createDirectory(temp.resolve("b dir"));
        ScanRequest request = new ScanRequest(
                List.of(first, second), null, 0, ThreatAction.REPORT, null, List.of(), List.of(), null, null);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertTrue(command.contains("--recursive"));
        assertEquals(first.toAbsolutePath().toString(), command.get(command.size() - 2));
        assertEquals(second.toAbsolutePath().toString(), command.get(command.size() - 1));
    }

    @Test
    void scanAddsUnofficialDatabaseAfterOfficialAndYaraWhenPresent() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path db = Files.createDirectory(temp.resolve("database"));
        Path rules = Files.createDirectories(temp.resolve("rules"));
        Files.writeString(rules.resolve("local.yar"), "rule local { condition: false }");
        Path unofficial = Files.createDirectories(temp.resolve("unofficial"));
        Files.writeString(unofficial.resolve("extra.ndb"), "sig");
        ScanRequest request = new ScanRequest(
                List.of(file), db, 0, ThreatAction.REPORT, null, List.of(), List.of(), rules, unofficial);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        int officialIndex = command.indexOf("--database=" + db.toAbsolutePath());
        int rulesIndex = command.indexOf("--database=" + rules.toAbsolutePath());
        int unofficialIndex = command.indexOf("--database=" + unofficial.toAbsolutePath());
        assertTrue(officialIndex >= 0);
        assertTrue(rulesIndex > officialIndex);
        assertTrue(unofficialIndex > rulesIndex);
    }

    @Test
    void scanOmitsUnofficialDatabaseWhenDirectoryHasNoSignatureFiles() throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
        Path db = Files.createDirectory(temp.resolve("database"));
        Path unofficial = Files.createDirectories(temp.resolve("unofficial"));
        Files.writeString(unofficial.resolve("readme.txt"), "no sigs");
        ScanRequest request = new ScanRequest(
                List.of(file), db, 0, ThreatAction.REPORT, null, List.of(), List.of(), null, unofficial);

        List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

        assertEquals(1, command.stream().filter(part -> part.startsWith("--database=")).count());
        assertTrue(command.contains("--database=" + db.toAbsolutePath()));
    }
}