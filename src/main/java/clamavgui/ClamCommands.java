package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Locale;
import java.util.stream.Stream;

final class ClamCommands {
    private ClamCommands() {
    }

    static List<String> scan(Path clamscan, ScanRequest request) {
        List<String> command = new ArrayList<>();
        command.add(clamscan.toString());
        command.add("--infected");
        command.add("--fail-if-cvd-older-than=7");
        boolean recursive = request.targets().stream().anyMatch(Files::isDirectory);
        if (recursive) {
            command.add("--recursive");
        }
        if (request.database() != null) {
            command.add("--database=" + request.database().toAbsolutePath());
        }
        Path rulesDir = request.rulesDir();
        if (rulesDir != null && YaraRules.present(rulesDir)) {
            command.add("--database=" + rulesDir.toAbsolutePath());
        }
        Path unofficialDir = request.unofficialDir();
        if (hasUnofficialSignatures(unofficialDir)) {
            command.add("--database=" + unofficialDir.toAbsolutePath());
        }
        if (request.maxFileSizeMb() > 0) {
            command.add("--max-filesize=" + request.maxFileSizeMb() + "M");
        }
        if (request.action() == ThreatAction.DELETE) {
            command.add("--remove");
        }
        if (request.action() == ThreatAction.QUARANTINE) {
            command.add("--move=" + request.quarantineDir().toAbsolutePath());
        }
        for (String pattern : request.excludeFiles()) {
            command.add("--exclude=" + pattern);
        }
        for (String pattern : request.excludeDirs()) {
            command.add("--exclude-dir=" + pattern);
        }
        for (String pattern : AppDataExclusions.directoryPatterns()) {
            command.add("--exclude-dir=" + pattern);
        }
        command.add("--");
        for (Path target : request.targets()) {
            command.add(target.toAbsolutePath().toString());
        }
        return command;
    }

    static List<String> clamdScan(Path clamdscan, List<Path> targets) {
        List<String> command = new ArrayList<>();
        command.add(clamdscan.toString());
        command.add("--");
        for (Path target : targets) {
            command.add(target.toAbsolutePath().toString());
        }
        return command;
    }

    static List<String> windowScan(Path clamscan, Path clamdscan, boolean preferClamd, ScanRequest request) {
        if (preferClamd && clamdscan != null && request.action() == ThreatAction.REPORT) {
            return clamdScan(clamdscan, request.targets());
        }
        return scan(clamscan, request);
    }

    static Path windowScanWorkingDir(Path clamscan, Path clamdscan, boolean preferClamd, ScanRequest request) {
        if (preferClamd && clamdscan != null && request.action() == ThreatAction.REPORT) {
            return clamdscan.getParent();
        }
        return clamscan.getParent();
    }

    static List<String> version(Path clamscan) {
        return version(clamscan, null);
    }

    static List<String> version(Path clamscan, Path database) {
        if (database == null) {
            return List.of(clamscan.toString(), "--version");
        }
        return List.of(
                clamscan.toString(),
                "--version",
                "--database=" + database.toAbsolutePath());
    }

    static List<String> update(Path freshclam, Path configFile) {
        return List.of(
                freshclam.toString(),
                "--config-file=" + configFile.toAbsolutePath(),
                "--stdout"
        );
    }

    static List<String> fangfrischUpdate(Path fangfrisch, Path config) {
        return fangfrischCommand(fangfrisch, config, "refresh");
    }

    static List<String> fangfrischInitdb(Path fangfrisch, Path config) {
        return fangfrischCommand(fangfrisch, config, "initdb");
    }

    static List<List<String>> fangfrischUpdateSteps(Path fangfrisch, Path config, Path metadataDatabase) {
        List<List<String>> steps = new ArrayList<>();
        if (!Files.exists(Objects.requireNonNull(metadataDatabase))) {
            steps.add(fangfrischInitdb(fangfrisch, config));
        }
        steps.add(fangfrischUpdate(fangfrisch, config));
        return steps;
    }

    private static List<String> fangfrischCommand(Path fangfrisch, Path config, String action) {
        return List.of(
                fangfrisch.toString(),
                "--conf",
                config.toAbsolutePath().toString(),
                action
        );
    }

    private static boolean hasUnofficialSignatures(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return false;
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.anyMatch(ClamCommands::isUnofficialSignatureFile);
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isUnofficialSignatureFile(Path path) {
        if (!Files.isRegularFile(path)) {
            return false;
        }
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".ndb")
                || name.endsWith(".hdb")
                || name.endsWith(".ldb")
                || name.endsWith(".yar")
                || name.endsWith(".yara");
    }
}