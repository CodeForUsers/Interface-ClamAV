package clamavgui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class ScanPresets {
    private ScanPresets() {
    }

    static Path currentHome() {
        return Path.of(System.getProperty("user.home"));
    }

    static List<Path> quickTargets(Path home) {
        List<Path> targets = new ArrayList<>();
        addIfDirectory(targets, home.resolve("Downloads"));
        addIfDirectory(targets, home.resolve("Desktop"));
        return List.copyOf(targets);
    }

    static List<Path> fullTargets(Path home) {
        return List.of(home);
    }

    static String historyLabel(List<Path> targets) {
        if (targets == null || targets.isEmpty()) {
            return "";
        }
        StringBuilder label = new StringBuilder();
        for (int i = 0; i < targets.size(); i++) {
            if (i > 0) {
                label.append(", ");
            }
            label.append(targets.get(i));
        }
        return label.toString();
    }

    private static void addIfDirectory(List<Path> targets, Path folder) {
        if (Files.isDirectory(folder)) {
            targets.add(folder);
        }
    }
}
