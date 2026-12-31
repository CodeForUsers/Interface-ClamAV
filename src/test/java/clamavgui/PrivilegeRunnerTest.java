package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PrivilegeRunnerTest {
    @Test
    void macElevationKeepsTheRuleNameOutOfTheScript() {
        List<String> elevated = PrivilegeRunner.elevated(
                List.of("/usr/sbin/netsh", "advfirewall", "name=Web Rule"),
                "mac");
        assertEquals("/usr/bin/osascript", elevated.get(0));
        assertTrue(elevated.contains("name=Web Rule"));
        assertFalse(elevated.get(2).contains("Web Rule"));
    }

    @Test
    void linuxElevationPrefixesPkexecAndKeepsOriginalArguments() {
        List<String> command = List.of("ufw", "allow", "8080/tcp");
        List<String> elevated = PrivilegeRunner.elevated(command, "linux");
        assertEquals("pkexec", elevated.get(0));
        assertEquals(command, elevated.subList(1, elevated.size()));
        assertFalse(elevated.contains("bash"));
        assertFalse(elevated.contains("cmd.exe"));
    }

    @Test
    void windowsElevationUsesPowershellAndKeepsTheRuleNameOutOfTheScript() throws Exception {
        List<String> command = List.of("netsh", "advfirewall", "firewall", "add", "rule", "name=Web Rule");
        List<String> elevated = PrivilegeRunner.elevated(command, "windows");
        assertEquals("powershell.exe", elevated.get(0));
        assertEquals("-NoProfile", elevated.get(1));
        assertTrue(elevated.contains("-File"));
        assertFalse(elevated.contains("-Command"));
        int fileFlag = elevated.indexOf("-File");
        String script = Files.readString(Path.of(elevated.get(fileFlag + 1)));
        assertFalse(script.contains("Web Rule"));
        assertTrue(script.contains("$args"));
        assertEquals(command, elevated.subList(elevated.size() - command.size(), elevated.size()));
        assertEquals("netsh", elevated.get(elevated.size() - command.size()));
        assertEquals("name=Web Rule", elevated.get(elevated.size() - command.size() + 5));
        assertFalse(elevated.contains("cmd.exe"));
        assertFalse(elevated.contains("bash"));
    }

    @Test
    void windowsCancellationIsDistinctFromOtherElevationFailures() {
        assertTrue(PrivilegeRunner.cancelled(new PrivilegeRunner.CommandResult(1223, "The operation was canceled by the user.")));
        assertFalse(PrivilegeRunner.cancelled(new PrivilegeRunner.CommandResult(1, "Start-Process failed: file not found")));
        assertFalse(PrivilegeRunner.cancelled(new PrivilegeRunner.CommandResult(1, "netsh failed")));
    }
}
