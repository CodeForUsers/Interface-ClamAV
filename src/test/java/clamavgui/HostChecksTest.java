package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HostChecksTest {
    @Test
    void buildsReadOnlyCheckCommands() {
        Path rkhunter = Path.of("/usr/bin/rkhunter");
        Path lynis = Path.of("/usr/bin/lynis");
        assertEquals(List.of("/usr/bin/rkhunter", "--check", "--sk", "--nocolors"),
                HostChecks.command("rkhunter", rkhunter));
        assertEquals(List.of("/usr/bin/lynis", "audit", "system", "--quick"),
                HostChecks.command("lynis", lynis));
    }
}