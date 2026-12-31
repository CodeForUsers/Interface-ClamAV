package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThreatParserTest {
    @Test
    void parsesFoundLineWithSpacesInThePath() {
        var threat = ThreatParser.parse("/tmp/clamav gui scan/eicar.com: Win.Test.EICAR_HDB-1 FOUND");
        assertTrue(threat.isPresent());
        assertEquals(Path.of("/tmp/clamav gui scan/eicar.com"), threat.get().file());
        assertEquals("Win.Test.EICAR_HDB-1", threat.get().signature());
    }

    @Test
    void ignoresSummaryAndOkLines() {
        assertTrue(ThreatParser.parse("Infected files: 1").isEmpty());
        assertTrue(ThreatParser.parse("/tmp/limpio.txt: OK").isEmpty());
        assertEquals(1, ThreatParser.parseAll(List.of(
                "/tmp/a.txt: Eicar-Test-Signature FOUND",
                "Infected files: 1"
        )).size());
    }
}