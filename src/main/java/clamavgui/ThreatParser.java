package clamavgui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ThreatParser {
    private static final Pattern FOUND = Pattern.compile("^(.*): (.+) FOUND$");

    private ThreatParser() {
    }

    static Optional<Threat> parse(String line) {
        Matcher matcher = FOUND.matcher(line);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new Threat(Path.of(matcher.group(1)), matcher.group(2)));
    }

    static List<Threat> parseAll(List<String> lines) {
        List<Threat> threats = new ArrayList<>();
        for (String line : lines) {
            parse(line).ifPresent(threats::add);
        }
        return threats;
    }
}