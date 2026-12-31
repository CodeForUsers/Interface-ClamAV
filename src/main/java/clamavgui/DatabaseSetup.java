package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class DatabaseSetup {
    private DatabaseSetup() {
    }

    static Path ensureConfig() throws IOException {
        Path dataDir = AppPaths.dataDir();
        Path database = AppPaths.databaseDir();
        Path config = AppPaths.configFile();
        Files.createDirectories(database);
        if (Files.exists(config)) {
            return config;
        }
        String contents = """
                # Generado por ClamAV GUI. No incluye la directiva Example.
                DatabaseDirectory "%s"
                UpdateLogFile "%s"
                LogFileMaxSize 2M
                LogTime yes
                DatabaseMirror database.clamav.net
                Checks 12
                """.formatted(
                database.toAbsolutePath(),
                dataDir.resolve("freshclam.log").toAbsolutePath()
        );
        Files.writeString(config, contents, StandardCharsets.UTF_8);
        return config;
    }
}
