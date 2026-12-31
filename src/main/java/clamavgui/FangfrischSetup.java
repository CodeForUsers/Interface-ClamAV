package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class FangfrischSetup {
    private FangfrischSetup() {
    }

    static Path ensureConfig() throws IOException {
        return ensureConfig(AppPaths.dataDir());
    }

    static Path ensureConfig(Path dataDir) throws IOException {
        Path unofficial = dataDir.resolve("unofficial");
        Path config = dataDir.resolve("fangfrisch.conf");
        Files.createDirectories(unofficial);
        if (Files.exists(config)) {
            return config;
        }
        Path sqlite = dataDir.resolve("fangfrisch.sqlite").toAbsolutePath();
        String dbUrl = sqliteDbUrl(sqlite);
        String contents = """
                [DEFAULT]
                db_url = %s
                local_directory = %s
                max_size = 10MB

                [sanesecurity]
                enabled = yes

                [urlhaus]
                enabled = no
                """.formatted(
                dbUrl,
                unofficial.toAbsolutePath()
        );
        Files.writeString(config, contents, StandardCharsets.UTF_8);
        return config;
    }

    static String sqliteDbUrl(Path sqliteFile) {
        String path = sqliteFile.toAbsolutePath().toString().replace('\\', '/');
        return "sqlite:///" + path;
    }
}