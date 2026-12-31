package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class AppDataExclusions {
    private AppDataExclusions() {
    }

    static List<String> directoryPatterns() {
        return directoryPatterns(List.of(
                AppPaths.quarantineDir(),
                AppPaths.rulesDir(),
                AppPaths.unofficialDir(),
                AppPaths.databaseDir(),
                AppPaths.historyDir()));
    }

    static List<String> directoryPatterns(List<Path> directories) {
        Set<String> patterns = new LinkedHashSet<>();
        for (Path directory : directories) {
            addPathPatterns(patterns, directory);
        }
        return List.copyOf(patterns);
    }

    private static void addPathPatterns(Set<String> patterns, Path directory) {
        Path absolute = directory.toAbsolutePath().normalize();
        patterns.add(PosixRegex.anchoredDirectory(absolute.toString()));
        Path real = realPathOrClosest(absolute);
        if (real != null) {
            Path normalizedReal = real.toAbsolutePath().normalize();
            if (!normalizedReal.equals(absolute)) {
                patterns.add(PosixRegex.anchoredDirectory(normalizedReal.toString()));
            }
        }
    }

    static Path realPathOrClosest(Path path) {
        try {
            if (Files.exists(path)) {
                return path.toRealPath();
            }
            Path current = path;
            Path suffix = Path.of("");
            while (current != null && !Files.exists(current)) {
                Path name = current.getFileName();
                suffix = suffix.toString().isEmpty() ? name : name.resolve(suffix);
                current = current.getParent();
            }
            if (current == null) {
                return path;
            }
            Path realParent = current.toRealPath();
            return suffix.toString().isEmpty() ? realParent : realParent.resolve(suffix);
        } catch (IOException e) {
            return path;
        }
    }
}
