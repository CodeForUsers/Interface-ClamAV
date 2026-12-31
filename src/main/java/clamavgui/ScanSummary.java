package clamavgui;

import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ScanSummary {
    private static final Pattern SCANNED_FILES = Pattern.compile("^Scanned files:\\s+(\\d+)\\s*$");

    private ScanSummary() {
    }

    static OptionalInt scannedFiles(List<String> lines) {
        if (lines == null) {
            return OptionalInt.empty();
        }
        Integer found = null;
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            Matcher matcher = SCANNED_FILES.matcher(line.trim());
            if (matcher.matches()) {
                found = Integer.parseInt(matcher.group(1));
            }
        }
        return found == null ? OptionalInt.empty() : OptionalInt.of(found);
    }

    static boolean noFilesScanned(List<String> lines) {
        OptionalInt count = scannedFiles(lines);
        return count.isPresent() && count.getAsInt() == 0;
    }

    static String finishedStatus(int exitCode, List<String> lines) {
        if (exitCode == 0) {
            if (noFilesScanned(lines)) {
                return Messages.get("scan.noFiles");
            }
            return Messages.get("scan.clean");
        }
        if (exitCode == 1) {
            return Messages.get("scan.infected");
        }
        return Messages.get("scan.errors");
    }
}
