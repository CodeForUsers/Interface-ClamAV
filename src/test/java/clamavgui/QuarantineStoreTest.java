package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuarantineStoreTest {
    @Test
    void recordsRestoresAndDeletesAQuarantinedFile(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Path stored = Files.writeString(session.resolve("sample.txt"), "bad");
        Path original = temp.resolve("inbox").resolve("sample.txt");
        Files.createDirectories(original.getParent());

        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
        QuarantineItem item = store.record(new Threat(original, "Test.Signature"), stored);

        assertEquals(stored, item.stored());
        assertEquals(1, store.list().size());

        store.restore(item);
        assertTrue(Files.exists(original));
        assertTrue(store.list().isEmpty());
    }

    @Test
    void recordsTwoFilesWithTheSameNameToDifferentDestinations(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Path firstStored = Files.writeString(session.resolve("same.txt"), "first");
        Path secondStored = Files.writeString(session.resolve("same.txt.001"), "second");
        Path firstOriginal = temp.resolve("a").resolve("same.txt");
        Path secondOriginal = temp.resolve("b").resolve("same.txt");

        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
        QuarantineItem first = store.record(new Threat(firstOriginal, "Test.Signature"), firstStored);
        QuarantineItem second = store.record(new Threat(secondOriginal, "Test.Signature"), secondStored);

        assertEquals(firstStored, first.stored());
        assertEquals(secondStored, second.stored());
        assertEquals("first", Files.readString(first.stored()));
        assertEquals("second", Files.readString(second.stored()));
        assertEquals(2, store.list().size());
    }

    @Test
    void refusesToGuessAStoredFileWhenTheDestinationIsMissing(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Files.writeString(session.resolve("other.txt"), "other");
        Path original = temp.resolve("inbox").resolve("missing.txt");
        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));

        assertThrows(java.io.IOException.class, () -> store.record(
                new Threat(original, "Test.Signature"),
                session.resolve("missing.txt")));
        assertTrue(store.list().isEmpty());
    }

    @Test
    void writesIndexThroughATemporaryFile(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Path stored = Files.writeString(session.resolve("sample.txt"), "bad");
        Path original = temp.resolve("inbox").resolve("sample.txt");
        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
        store.record(new Threat(original, "Test.Signature"), stored);

        Path index = temp.resolve("quarantine").resolve("index.tsv");
        assertTrue(Files.isRegularFile(index));
        assertTrue(Files.readString(index).contains(stored.toString()));
        assertTrue(Files.notExists(temp.resolve("quarantine").resolve("index.tsv.tmp")));
        List<QuarantineItem> items = store.list();
        assertEquals(1, items.size());
    }
}
