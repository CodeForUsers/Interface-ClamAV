package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class AbuseChKeyStore {
    private final Path file;

    AbuseChKeyStore(Path file) {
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

    void save(String key) throws IOException {
        String value = key == null ? "" : key.trim();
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

    static String publicState(AbuseChKeyStore store, boolean rejected) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("keySaved", !store.load().isBlank());
        state.put("keyRejected", rejected);
        return Json.stringify(state);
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
