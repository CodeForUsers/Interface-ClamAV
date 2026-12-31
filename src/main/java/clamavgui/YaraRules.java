package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class YaraRules {
    private YaraRules() {
    }

    static boolean present(Path rulesDir) {
        if (rulesDir == null || !Files.isDirectory(rulesDir)) {
            return false;
        }
        try (var entries = Files.list(rulesDir)) {
            return entries.anyMatch(YaraRules::isRuleFile);
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isRuleFile(Path path) {
        if (!Files.isRegularFile(path)) {
            return false;
        }
        String name = path.getFileName().toString().toLowerCase();
        return name.endsWith(".yar") || name.endsWith(".yara");
    }
}