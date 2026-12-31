package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class EngineStore {
    private EngineStore() {
    }

    static boolean wizardSeen() {
        Path file = AppPaths.engineWizardFile();
        if (!Files.isRegularFile(file)) {
            return false;
        }
        Properties properties = new Properties();
        try (var in = Files.newInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            return false;
        }
        return Boolean.parseBoolean(properties.getProperty("seen", "false"));
    }

    static void markWizardSeen() throws IOException {
        Files.createDirectories(AppPaths.dataDir());
        Properties properties = new Properties();
        properties.setProperty("seen", "true");
        try (var out = Files.newOutputStream(AppPaths.engineWizardFile())) {
            properties.store(out, "ClamAV GUI");
        }
    }

    static String installedVersion() {
        Path file = AppPaths.engineDir().resolve("version.txt");
        if (!Files.isRegularFile(file)) {
            return "";
        }
        try {
            return Files.readString(file).trim();
        } catch (IOException e) {
            return "";
        }
    }

    static boolean usingPrivateCopy(Path clamscan) {
        if (clamscan == null) {
            return false;
        }
        Path engine = AppPaths.engineDir().toAbsolutePath().normalize();
        return clamscan.toAbsolutePath().normalize().startsWith(engine);
    }
}
