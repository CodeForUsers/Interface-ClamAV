package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class PosixRegexTest {
    @Test
    void escapesDotsAndKeepsSpaces() {
        assertEquals(
                "^/tmp/clamgui-rename\\.V3EM7I/home/ClamAV GUI/quarantine(/|$)",
                PosixRegex.anchoredDirectory("/tmp/clamgui-rename.V3EM7I/home/ClamAV GUI/quarantine"));
    }

    @Test
    void doesNotUsePatternQuoteMarkers() {
        String escaped = PosixRegex.escapeLiteral("/tmp/a.b");
        assertFalse(escaped.contains("\\Q"));
        assertFalse(escaped.contains("\\E"));
        assertEquals("/tmp/a\\.b", escaped);
    }
}
