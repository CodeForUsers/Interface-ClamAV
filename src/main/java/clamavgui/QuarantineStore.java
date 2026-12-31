package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class QuarantineStore {
    private static final DateTimeFormatter SESSION_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path root;

    QuarantineStore(Path root) {
        this.root = root;
    }

    Path sessionDir() throws IOException {
        Files.createDirectories(root);
        Path session = root.resolve(LocalDateTime.now().format(SESSION_FORMAT));
        if (Files.exists(session)) {
            session = root.resolve(LocalDateTime.now().format(SESSION_FORMAT) + "-" + UUID.randomUUID());
        }
        return Files.createDirectory(session);
    }

    synchronized QuarantineItem record(Threat threat, Path stored) throws IOException {
        Files.createDirectories(root);
        if (stored == null || !Files.isRegularFile(stored)) {
            throw new IOException("No quarantined file found at " + stored);
        }
        Path normalizedStored = stored.toAbsolutePath().normalize();
        for (QuarantineItem existing : list()) {
            if (existing.stored().toAbsolutePath().normalize().equals(normalizedStored)) {
                return existing;
            }
        }
        String id = UUID.randomUUID().toString();
        QuarantineItem item = new QuarantineItem(id, threat.file(), stored, threat.signature());
        List<QuarantineItem> items = new ArrayList<>(list());
        items.add(item);
        writeIndex(items);
        return item;
    }

    synchronized List<QuarantineItem> list() throws IOException {
        Path index = indexFile();
        if (!Files.isRegularFile(index)) {
            return List.of();
        }
        List<QuarantineItem> items = new ArrayList<>();
        for (String line : Files.readAllLines(index, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            items.add(parseLine(line));
        }
        return List.copyOf(items);
    }

    synchronized void restore(QuarantineItem item) throws IOException {
        if (Files.exists(item.original())) {
            throw new IOException("Original file already exists: " + item.original());
        }
        Files.createDirectories(item.original().getParent());
        Files.move(item.stored(), item.original());
        removeIndexRow(item.id());
    }

    synchronized void delete(QuarantineItem item) throws IOException {
        Files.deleteIfExists(item.stored());
        removeIndexRow(item.id());
    }

    private Path indexFile() {
        return root.resolve("index.tsv");
    }

    private void writeIndex(List<QuarantineItem> items) throws IOException {
        Path index = indexFile();
        if (items.isEmpty()) {
            Files.deleteIfExists(index);
            Files.deleteIfExists(tempIndexFile());
            return;
        }
        StringBuilder contents = new StringBuilder();
        for (QuarantineItem item : items) {
            contents.append(String.join(
                    "\t",
                    item.id(),
                    item.original().toString(),
                    item.stored().toString(),
                    item.signature()));
            contents.append('\n');
        }
        Path temp = tempIndexFile();
        Files.writeString(temp, contents.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, index, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, index, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Path tempIndexFile() {
        return root.resolve("index.tsv.tmp");
    }

    private void removeIndexRow(String id) throws IOException {
        List<QuarantineItem> kept = list().stream().filter(item -> !item.id().equals(id)).toList();
        writeIndex(kept);
    }

    private static QuarantineItem parseLine(String line) {
        String[] parts = line.split("\t", 4);
        return new QuarantineItem(parts[0], Path.of(parts[1]), Path.of(parts[2]), parts[3]);
    }
}
