package clamavgui;

import java.nio.file.Path;
import java.util.List;

final class HostChecks {
    private HostChecks() {
    }

    static List<String> command(String tool, Path executable) {
        return switch (tool) {
            case "rkhunter" -> List.of(
                    executable.toString(),
                    "--check",
                    "--sk",
                    "--nocolors");
            case "lynis" -> List.of(
                    executable.toString(),
                    "audit",
                    "system",
                    "--quick");
            default -> throw new IllegalArgumentException("Unknown host check tool: " + tool);
        };
    }
}