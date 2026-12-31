package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class SignatureInfoTest {
    @Test
    void parsesEngineDailyVersionAndDate() {
        SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
        assertEquals("1.5.5", info.engine());
        assertEquals("28226", info.dailyVersion());
        assertEquals(LocalDateTime.of(2026, 12, 30, 7, 25, 4), info.dailyDate());
    }

    @Test
    void parsesAsctimeDayPaddingWithExtraSpaces() {
        SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec  9 07:25:04 2026");
        assertEquals("1.5.5", info.engine());
        assertEquals("28226", info.dailyVersion());
        assertEquals(LocalDateTime.of(2026, 12, 9, 7, 25, 4), info.dailyDate());
    }

    @Test
    void marksSignaturesOlderThanSevenDays() {
        SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
        assertFalse(info.stale(LocalDateTime.of(2027, 1, 5, 7, 25, 4), 7));
        assertTrue(info.stale(LocalDateTime.of(2027, 1, 7, 7, 25, 5), 7));
    }

    @Test
    void staleUsesElapsedAgeNotCalendarDays() {
        SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
        assertFalse(info.stale(LocalDateTime.of(2027, 1, 6, 7, 25, 4), 7));
        assertTrue(info.stale(LocalDateTime.of(2027, 1, 6, 7, 25, 5), 7));
    }
}