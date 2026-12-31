package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class YaraRulesTest {
    @Test
    void detectsYaraFilesAndIgnoresOtherFiles(@TempDir Path temp) throws Exception {
        Path rules = Files.createDirectory(temp.resolve("rules"));
        Files.writeString(rules.resolve("notes.txt"), "no");
        assertFalse(YaraRules.present(rules));
        Files.writeString(rules.resolve("local.yar"), "rule local { condition: false }");
        assertTrue(YaraRules.present(rules));
    }
}