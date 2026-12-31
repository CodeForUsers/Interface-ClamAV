package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScheduledRunClaimTest {
    @Test
    void firstClaimSucceedsAndSecondClaimOnTheSameDayFails(@TempDir Path temp) throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 31);
        assertEquals(ScheduledRunClaim.Result.CLAIMED, ScheduledRunClaim.claim(temp, day));
        assertEquals(ScheduledRunClaim.Result.ALREADY, ScheduledRunClaim.claim(temp, day));
        assertTrue(ScheduledRunClaim.alreadyClaimed(temp, day));
    }

    @Test
    void nextDayCanBeClaimedAgain(@TempDir Path temp) throws Exception {
        assertEquals(
                ScheduledRunClaim.Result.CLAIMED,
                ScheduledRunClaim.claim(temp, LocalDate.of(2026, 12, 31)));
        assertEquals(
                ScheduledRunClaim.Result.CLAIMED,
                ScheduledRunClaim.claim(temp, LocalDate.of(2027, 1, 1)));
        assertFalse(ScheduledRunClaim.alreadyClaimed(temp, LocalDate.of(2026, 12, 30)));
    }
}
