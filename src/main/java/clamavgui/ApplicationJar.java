package clamavgui;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

final class ApplicationJar {
    private ApplicationJar() {
    }

    static Path javaExecutable() {
        String home = System.getProperty("java.home", "");
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path java = Path.of(home, "bin", windows ? "java.exe" : "java");
        return java.toAbsolutePath().normalize();
    }

    static Optional<Path> runningJar() {
        try {
            var source = App.class.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) {
                return Optional.empty();
            }
            URI location = source.getLocation().toURI();
            Path path = Path.of(location).toAbsolutePath().normalize();
            if (!Files.isRegularFile(path)) {
                return Optional.empty();
            }
            String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".jar")) {
                return Optional.empty();
            }
            return Optional.of(path);
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
