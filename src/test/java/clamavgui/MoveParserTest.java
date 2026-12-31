package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MoveParserTest {
    @Test
    void parsesMoveLineWithRealPath() {
        var move = MoveParser.parse(
                "/tmp/clamgui-move.gxRkIo/inbox/one.txt (real path: '/private/tmp/clamgui-move.gxRkIo/inbox/one.txt'): moved to '/private/tmp/clamgui-move.gxRkIo/session/one.txt'");
        assertTrue(move.isPresent());
        assertEquals(Path.of("/tmp/clamgui-move.gxRkIo/inbox/one.txt"), move.get().reported());
        assertEquals(Path.of("/private/tmp/clamgui-move.gxRkIo/inbox/one.txt"), move.get().realPath());
        assertEquals(Path.of("/private/tmp/clamgui-move.gxRkIo/session/one.txt"), move.get().destination());
        assertTrue(move.get().matches(Path.of("/tmp/clamgui-move.gxRkIo/inbox/one.txt")));
    }

    @Test
    void parsesMoveLineWithoutRealPath() {
        var move = MoveParser.parse("/tmp/inbox/one.txt: moved to '/tmp/session/one.txt'");
        assertTrue(move.isPresent());
        assertEquals(Path.of("/tmp/inbox/one.txt"), move.get().reported());
        assertEquals(Path.of("/tmp/session/one.txt"), move.get().destination());
        assertTrue(move.get().realPath() == null);
    }

    @Test
    void ignoresFoundAndSummaryLines() {
        assertTrue(MoveParser.parse("/tmp/inbox/one.txt: ClamGUI.Harmless.Test.UNOFFICIAL FOUND").isEmpty());
        assertTrue(MoveParser.parse("Infected files: 1").isEmpty());
    }
}
