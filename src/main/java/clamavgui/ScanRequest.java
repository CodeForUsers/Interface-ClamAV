package clamavgui;

import java.nio.file.Path;
import java.util.List;

record ScanRequest(
        List<Path> targets,
        Path database,
        int maxFileSizeMb,
        ThreatAction action,
        Path quarantineDir,
        List<String> excludeFiles,
        List<String> excludeDirs,
        Path rulesDir,
        Path unofficialDir
) {
}