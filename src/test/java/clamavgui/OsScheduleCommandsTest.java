package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class OsScheduleCommandsTest {
    private static final OsScheduleCommands.Launch LAUNCH = new OsScheduleCommands.Launch(
            Path.of("/opt/java/bin/java"),
            Path.of("/opt/clamav-gui.jar"),
            Path.of("/tmp/scan-target"));

    @Test
    void macWindowsAndLinuxBuildersUseSeparateArgumentsAndTheScanTarget() {
        assertScanArguments(OsScheduleCommands.macProgramArguments(LAUNCH));
        assertScanArguments(OsScheduleCommands.linuxExecArguments(LAUNCH));

        List<String> windows = OsScheduleCommands.windowsCreate("ClamAVGUI-DailyScan-test", LAUNCH, "09:00");
        assertTrue(windows.size() > 1);
        assertContainsScanAndTarget(windows);
        assertNoShell(windows);
        assertNoShell(OsScheduleCommands.windowsDelete("ClamAVGUI-DailyScan-test"));
        assertNoShell(OsScheduleCommands.macBootstrap("501", Path.of("/tmp/clamav-gui-scan.plist")));
        assertNoShell(OsScheduleCommands.macBootout("501", "com.codeforusers.clamav-gui.scan.test"));
        assertNoShell(OsScheduleCommands.linuxDaemonReload());
        assertNoShell(OsScheduleCommands.linuxEnable("clamav-gui-daily-scan-test.timer"));
        assertNoShell(OsScheduleCommands.linuxDisable("clamav-gui-daily-scan-test.timer"));
    }

    @Test
    void windowsTaskReceivesTheProgramWithoutCmd() {
        List<String> windows = OsScheduleCommands.windowsCreate("ClamAVGUI-DailyScan-test", LAUNCH, "09:00");
        assertTrue(windows.getFirst().toLowerCase(Locale.ROOT).contains("schtasks"));
        assertTrue(windows.contains("/Create") || windows.contains("/CREATE"));
        String joined = String.join(" ", windows);
        assertTrue(joined.contains("--scan"));
        assertTrue(joined.contains("/tmp/scan-target"));
        assertFalse(joined.toLowerCase(Locale.ROOT).contains("cmd.exe"));
    }

    private static void assertScanArguments(List<String> command) {
        assertTrue(command.size() > 1);
        assertTrue(command.contains("--scan"));
        assertTrue(command.contains("/tmp/scan-target"));
        assertTrue(command.contains("-jar"));
        assertTrue(command.contains("/opt/clamav-gui.jar"));
        assertTrue(command.contains("/opt/java/bin/java"));
        assertNoShell(command);
    }

    private static void assertContainsScanAndTarget(List<String> command) {
        String joined = String.join(" ", command);
        assertTrue(joined.contains("--scan"));
        assertTrue(joined.contains("/tmp/scan-target"));
    }

    private static void assertNoShell(List<String> command) {
        for (String argument : command) {
            String lower = argument.toLowerCase(Locale.ROOT);
            assertFalse(lower.contains("cmd.exe"));
            assertFalse(lower.equals("bash") || lower.endsWith("/bash") || lower.endsWith("\\bash"));
            assertFalse(lower.contains("powershell"));
        }
    }
}
