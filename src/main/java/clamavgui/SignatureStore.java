package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

final class SignatureStore {
    private SignatureStore() {
    }

    static boolean hasSignatures(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return false;
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.anyMatch(SignatureStore::isSignatureFile);
        } catch (IOException e) {
            return false;
        }
    }

    static Optional<Path> findDatabase(Path preferred) {
        for (Path candidate : candidates(preferred)) {
            if (hasSignatures(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    static List<Path> candidates(Path preferred) {
        List<Path> dirs = new ArrayList<>();
        if (preferred != null) {
            dirs.add(preferred);
        }
        dirs.add(AppPaths.databaseDir());
        if (ClamAvLocator.isWindows()) {
            addSiblingDatabase(dirs, "ProgramFiles");
            addSiblingDatabase(dirs, "ProgramFiles(x86)");
            String home = System.getenv("CLAMAV_HOME");
            if (home != null && !home.isBlank()) {
                dirs.add(Path.of(home, "database"));
            }
        } else {
            dirs.add(Path.of("/opt/homebrew/var/lib/clamav"));
            dirs.add(Path.of("/usr/local/share/clamav"));
            dirs.add(Path.of("/var/lib/clamav"));
            dirs.add(Path.of("/opt/local/share/clamav"));
        }
        return dirs;
    }

    private static void addSiblingDatabase(List<Path> dirs, String env) {
        String value = System.getenv(env);
        if (value != null && !value.isBlank()) {
            dirs.add(Path.of(value, "ClamAV", "database"));
        }
    }

    private static boolean isSignatureFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".cvd") || name.endsWith(".cld");
    }
}
