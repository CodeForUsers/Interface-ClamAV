package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuarantineRecorderTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void pairsSameFileNamesWithTheirOwnDestinations(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Path firstStored = Files.writeString(session.resolve("same.txt"), "alpha");
        Path secondStored = Files.writeString(session.resolve("same.txt.001"), "beta");
        Path firstOriginal = temp.resolve("a").resolve("same.txt");
        Path secondOriginal = temp.resolve("b").resolve("same.txt");
        Files.createDirectories(firstOriginal.getParent());
        Files.createDirectories(secondOriginal.getParent());

        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
        QuarantineRecorder recorder = new QuarantineRecorder(store);
        recorder.accept(firstOriginal + ": Test.Signature FOUND");
        recorder.accept(firstOriginal + " (real path: '" + firstOriginal + "'): moved to '" + firstStored + "'");
        recorder.accept(secondOriginal + ": Test.Signature FOUND");
        recorder.accept(secondOriginal + " (real path: '" + secondOriginal + "'): moved to '" + secondStored + "'");

        QuarantineItem first = recorder.itemFor(new Threat(firstOriginal, "Test.Signature")).orElseThrow();
        QuarantineItem second = recorder.itemFor(new Threat(secondOriginal, "Test.Signature")).orElseThrow();
        assertEquals(firstStored, first.stored());
        assertEquals(secondStored, second.stored());
        assertEquals("alpha", Files.readString(first.stored()));
        assertEquals("beta", Files.readString(second.stored()));
        assertEquals(2, store.list().size());
    }

    @Test
    void recordsTwoDetectionsInOneSession(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Path firstStored = Files.writeString(session.resolve("one.txt"), "one");
        Path secondStored = Files.writeString(session.resolve("two.txt"), "two");
        Path firstOriginal = temp.resolve("inbox").resolve("one.txt");
        Path secondOriginal = temp.resolve("inbox").resolve("two.txt");

        QuarantineRecorder recorder = new QuarantineRecorder(new QuarantineStore(temp.resolve("quarantine")));
        recorder.recordOutstandingMoves(List.of(
                firstOriginal + ": Test.Signature FOUND",
                firstOriginal + ": moved to '" + firstStored + "'",
                secondOriginal + ": Test.Signature FOUND",
                secondOriginal + ": moved to '" + secondStored + "'"));

        assertEquals(firstStored, recorder.itemFor(new Threat(firstOriginal, "Test.Signature")).orElseThrow().stored());
        assertEquals(secondStored, recorder.itemFor(new Threat(secondOriginal, "Test.Signature")).orElseThrow().stored());
    }

    @Test
    void leavesADetectionUnmovedWhenNoMovedToLineArrives(@TempDir Path temp) throws Exception {
        Path session = Files.createDirectory(temp.resolve("session"));
        Files.writeString(session.resolve("other.txt"), "other");
        Path original = temp.resolve("inbox").resolve("stuck.txt");
        QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
        QuarantineRecorder recorder = new QuarantineRecorder(store);

        recorder.accept(original + ": Test.Signature FOUND");

        assertTrue(recorder.itemFor(new Threat(original, "Test.Signature")).isEmpty());
        assertEquals(1, recorder.unmovedDetections().size());
        assertTrue(store.list().isEmpty());
    }

    @Test
    void recordsTheVerifiedRealPathMoveFormat(@TempDir Path temp) throws Exception {
        Path stored = Files.createDirectories(temp.resolve("session")).resolve("one.txt");
        Files.writeString(stored, "payload");
        Path reported = Path.of("/tmp/clamgui-move.gxRkIo/inbox/one.txt");
        QuarantineRecorder recorder = new QuarantineRecorder(new QuarantineStore(temp.resolve("quarantine")));
        recorder.accept("/tmp/clamgui-move.gxRkIo/inbox/one.txt: ClamGUI.Harmless.Test.UNOFFICIAL FOUND");
        recorder.accept(
                "/tmp/clamgui-move.gxRkIo/inbox/one.txt (real path: '/private/tmp/clamgui-move.gxRkIo/inbox/one.txt'): moved to '"
                        + stored
                        + "'");

        QuarantineItem item = recorder.itemFor(
                new Threat(reported, "ClamGUI.Harmless.Test.UNOFFICIAL")).orElseThrow();
        assertEquals(stored, item.stored());
        assertEquals(reported, item.original());
    }
}
