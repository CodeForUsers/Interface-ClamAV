package clamavgui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class ClamAvLocator {
    record Tools(Path clamscan, Path freshclam, Path clamdscan) {
        boolean canUpdate() {
            return freshclam != null;
        }
    }

    private ClamAvLocator() {
    }

    static Optional<Tools> find() {
        return findPreferred(searchDirs(), AppPaths.engineDir());
    }

    static Optional<Tools> findPreferred(List<Path> systemDirs, Path engineDir) {
        Optional<Tools> system = findInDirs(systemDirs);
        if (system.isPresent()) {
            return system;
        }
        return findInDirs(engineDirs(engineDir));
    }

    static List<Path> engineDirs(Path engineDir) {
        List<Path> dirs = new ArrayList<>();
        if (engineDir == null || !Files.isDirectory(engineDir)) {
            return dirs;
        }
        try (var walk = Files.walk(engineDir, 8)) {
            walk.filter(Files::isDirectory).forEach(dirs::add);
        } catch (Exception ignored) {
        }
        return dirs;
    }

    static Optional<Path> findFangfrisch() {
        for (Path dir : searchDirs()) {
            Path fangfrisch = executable(dir, "fangfrisch");
            if (fangfrisch != null) {
                return Optional.of(fangfrisch);
            }
        }
        return Optional.empty();
    }

    static Optional<Path> findClamd() {
        return findExecutableInDirs("clamd", searchDaemonDirs());
    }

    static Optional<Path> findClamonacc() {
        return findExecutableInDirs("clamonacc", searchDaemonDirs());
    }

    static Optional<Path> findRkhunter() {
        if (!isLinux()) {
            return Optional.empty();
        }
        return findExecutableInDirs("rkhunter", searchDaemonDirs());
    }

    static Optional<Path> findLynis() {
        if (!isLinux()) {
            return Optional.empty();
        }
        return findExecutableInDirs("lynis", searchDaemonDirs());
    }

    static Optional<Path> findClamdInDirs(List<Path> dirs) {
        return findExecutableInDirs("clamd", dirs);
    }

    static Optional<Path> findExecutableInDirs(String name, List<Path> dirs) {
        for (Path dir : dirs) {
            Path binary = executable(dir, name);
            if (binary != null) {
                return Optional.of(binary);
            }
        }
        return Optional.empty();
    }

    static boolean isLinux() {
        return System.getProperty("os.name", "").toLowerCase().contains("linux");
    }

    static Optional<Tools> findInDirs(List<Path> dirs) {
        Path clamscan = null;
        Path freshclam = null;
        Path clamdscan = null;
        for (Path dir : dirs) {
            if (clamscan == null) {
                clamscan = executable(dir, "clamscan");
            }
            if (freshclam == null) {
                freshclam = executable(dir, "freshclam");
            }
            if (clamdscan == null) {
                clamdscan = executable(dir, "clamdscan");
            }
        }
        if (clamscan == null) {
            return Optional.empty();
        }
        return Optional.of(new Tools(clamscan, freshclam, clamdscan));
    }

    static List<Path> searchDirs() {
        Set<Path> dirs = new LinkedHashSet<>();
        String home = System.getenv("CLAMAV_HOME");
        if (home != null && !home.isBlank()) {
            dirs.add(Path.of(home));
        }
        if (isWindows()) {
            addEnvDir(dirs, "ProgramFiles", "ClamAV");
            addEnvDir(dirs, "ProgramFiles(x86)", "ClamAV");
        } else {
            dirs.add(Path.of("/opt/homebrew/bin"));
            dirs.add(Path.of("/usr/local/bin"));
            dirs.add(Path.of("/usr/bin"));
            dirs.add(Path.of("/opt/local/bin"));
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String part : path.split(File.pathSeparator)) {
                if (!part.isBlank()) {
                    dirs.add(Path.of(part));
                }
            }
        }
        return new ArrayList<>(dirs);
    }

    static List<Path> searchDaemonDirs() {
        Set<Path> dirs = new LinkedHashSet<>(searchDirs());
        if (!isWindows()) {
            dirs.add(Path.of("/usr/sbin"));
            dirs.add(Path.of("/usr/local/sbin"));
            dirs.add(Path.of("/opt/homebrew/sbin"));
            dirs.add(Path.of("/opt/local/sbin"));
        }
        return new ArrayList<>(dirs);
    }

    private static void addEnvDir(Set<Path> dirs, String env, String child) {
        String value = System.getenv(env);
        if (value != null && !value.isBlank()) {
            dirs.add(Path.of(value, child));
        }
    }

    private static Path executable(Path dir, String name) {
        Path plain = dir.resolve(name);
        if (Files.isRegularFile(plain) && Files.isExecutable(plain)) {
            return plain;
        }
        if (isWindows()) {
            Path exe = dir.resolve(name + ".exe");
            if (Files.isRegularFile(exe)) {
                return exe;
            }
        }
        return null;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
