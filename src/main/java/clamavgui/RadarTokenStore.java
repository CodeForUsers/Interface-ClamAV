package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Set;

final class RadarTokenStore {
    private final Path file;

    RadarTokenStore(Path file) {
        this.file = file;
    }

    String load() {
        try {
            if (!Files.exists(file)) {
                return "";
            }
            return Files.readString(file, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }

    void save(String token) throws IOException {
        String value = token == null ? "" : token.trim();
        if (value.isEmpty()) {
            clear();
            return;
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, value, StandardCharsets.UTF_8);
        restrict(file);
    }

    void clear() throws IOException {
        Files.deleteIfExists(file);
    }

    private static void restrict(Path file) {
        try {
            Set<PosixFilePermission> ownerOnly = EnumSet.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(file, ownerOnly);
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows no usa permisos POSIX.
        }
    }
}
