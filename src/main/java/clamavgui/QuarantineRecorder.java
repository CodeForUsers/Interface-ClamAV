package clamavgui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class QuarantineRecorder {
    private final QuarantineStore store;
    private final Map<String, Threat> detections = new LinkedHashMap<>();
    private final Map<String, QuarantineItem> recorded = new LinkedHashMap<>();
    private final List<String> failures = new ArrayList<>();

    QuarantineRecorder(QuarantineStore store) {
        this.store = store;
    }

    synchronized void accept(String line) {
        ThreatParser.parse(line).ifPresent(threat -> detections.put(key(threat.file()), threat));
        MoveParser.parse(line).ifPresent(this::recordMove);
    }

    synchronized Optional<QuarantineItem> itemFor(Threat threat) {
        QuarantineItem direct = recorded.get(key(threat.file()));
        if (direct != null) {
            return Optional.of(direct);
        }
        for (Map.Entry<String, QuarantineItem> entry : recorded.entrySet()) {
            if (pathsMatch(entry.getValue().original(), threat.file())) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    synchronized List<Threat> unmovedDetections() {
        List<Threat> unmoved = new ArrayList<>();
        for (Threat threat : detections.values()) {
            if (itemFor(threat).isEmpty()) {
                unmoved.add(threat);
            }
        }
        return List.copyOf(unmoved);
    }

    synchronized List<String> failures() {
        return List.copyOf(failures);
    }

    synchronized void recordOutstandingMoves(List<String> lines) {
        if (lines == null) {
            return;
        }
        for (String line : lines) {
            accept(line);
        }
    }

    private void recordMove(MoveParser.Move move) {
        Threat threat = matchingThreat(move);
        if (threat == null) {
            return;
        }
        String threatKey = key(threat.file());
        if (recorded.containsKey(threatKey)) {
            return;
        }
        Path destination = move.destination();
        try {
            QuarantineItem item = store.record(threat, destination);
            recorded.put(threatKey, item);
        } catch (IOException e) {
            failures.add(Messages.format("quarantine.recordFailed", threat.file()));
        }
    }

    private Threat matchingThreat(MoveParser.Move move) {
        for (Threat threat : detections.values()) {
            if (move.matches(threat.file())) {
                return threat;
            }
        }
        return null;
    }

    private static boolean pathsMatch(Path left, Path right) {
        if (left == null || right == null) {
            return false;
        }
        return left.equals(right)
                || left.toAbsolutePath().normalize().equals(right.toAbsolutePath().normalize());
    }

    private static String key(Path path) {
        return path.toAbsolutePath().normalize().toString();
    }
}
