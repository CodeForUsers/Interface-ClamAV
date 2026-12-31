package clamavgui;

import java.util.ArrayList;
import java.util.List;

record ExclusionRules(List<String> files, List<String> dirs) {
    static ExclusionRules parseLines(String text) {
        List<String> files = new ArrayList<>();
        List<String> dirs = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (trimmed.startsWith("dir:")) {
                String pattern = trimmed.substring("dir:".length()).trim();
                rejectInvalid(pattern);
                dirs.add(pattern);
            } else {
                rejectInvalid(trimmed);
                files.add(trimmed);
            }
        }
        return new ExclusionRules(List.copyOf(files), List.copyOf(dirs));
    }

    static boolean looksLikeShellWildcard(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String value = pattern.startsWith("dir:") ? pattern.substring("dir:".length()).trim() : pattern.trim();
        return value.contains("*") || value.contains("?");
    }

    static List<String> shellWildcardWarnings(String text) {
        List<String> warnings = new ArrayList<>();
        if (text == null) {
            return warnings;
        }
        for (String line : text.split("\n", -1)) {
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (looksLikeShellWildcard(trimmed)) {
                warnings.add(trimmed);
            }
        }
        return List.copyOf(warnings);
    }

    private static void rejectInvalid(String pattern) {
        if (pattern.indexOf('\t') >= 0 || pattern.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("invalid exclusion pattern");
        }
    }
}