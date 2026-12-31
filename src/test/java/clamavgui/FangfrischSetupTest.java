package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FangfrischSetupTest {
    @Test
    void writesConfigOnceAndKeepsUrlhausDisabled(@TempDir Path temp) throws Exception {
        Path config = FangfrischSetup.ensureConfig(temp);
        String first = Files.readString(config);
        Files.writeString(config, first + "\n# keep\n");
        FangfrischSetup.ensureConfig(temp);
        String second = Files.readString(config);
        assertTrue(first.contains("[sanesecurity]"));
        assertTrue(first.contains("enabled = yes"));
        assertTrue(first.contains("[urlhaus]"));
        assertTrue(first.contains("enabled = no"));
        assertTrue(second.contains("# keep"));
    }

    @Test
    void dbUrlKeepsLiteralSpacesInDataDirectory(@TempDir Path parent) throws Exception {
        Path dataDir = Files.createDirectories(parent.resolve("Application Support"));
        Path config = FangfrischSetup.ensureConfig(dataDir);
        String contents = Files.readString(config);
        int prefix = contents.indexOf("db_url = ");
        assertTrue(prefix >= 0);
        String dbUrlValue = contents.substring(prefix + "db_url = ".length());
        int end = dbUrlValue.indexOf('\n');
        if (end >= 0) {
            dbUrlValue = dbUrlValue.substring(0, end);
        }
        assertTrue(dbUrlValue.startsWith("sqlite:///"));
        assertTrue(dbUrlValue.contains("Application Support"), dbUrlValue);
        assertFalse(dbUrlValue.contains("%20"), "db_url must not percent-encode spaces for SQLAlchemy 1.4/2.0");
        assertTrue(contents.contains("local_directory = " + dataDir.resolve("unofficial").toAbsolutePath()));
    }
}