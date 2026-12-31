package clamavgui;

import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MoveParser {
    private static final Pattern MOVED = Pattern.compile(
            "^(.*?)(?: \\(real path: '(.*)'\\))?: moved to '(.*)'$");

    private MoveParser() {
    }

    record Move(Path reported, Path realPath, Path destination) {
        boolean matches(Path threatFile) {
            if (threatFile == null) {
                return false;
            }
            Path normalized = threatFile.toAbsolutePath().normalize();
            if (reported != null && reported.toAbsolutePath().normalize().equals(normalized)) {
                return true;
            }
            if (realPath != null && realPath.toAbsolutePath().normalize().equals(normalized)) {
                return true;
            }
            return threatFile.equals(reported) || threatFile.equals(realPath);
        }
    }

    static Optional<Move> parse(String line) {
        if (line == null) {
            return Optional.empty();
        }
        Matcher matcher = MOVED.matcher(line);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Path reported = Path.of(matcher.group(1));
        String real = matcher.group(2);
        Path destination = Path.of(matcher.group(3));
        return Optional.of(new Move(reported, real == null ? null : Path.of(real), destination));
    }
}
