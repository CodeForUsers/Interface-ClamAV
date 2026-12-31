package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class AutoUpdateDecisionTest {
    private static final SignatureInfo DAY_OLD = SignatureInfo.parse(
            "ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 31, 7, 25, 5);

    @Test
    void startsWhenSignaturesAreAtLeastOneDayOld() {
        assertTrue(AutoUpdateDecision.shouldStart(
                true, true, false, false, DAY_OLD, NOW, null));
    }

    @Test
    void startsWhenSignaturesAreMissing() {
        assertTrue(AutoUpdateDecision.shouldStart(
                true, true, false, true, null, NOW, null));
    }

    @Test
    void skipsWhenPreferenceIsOff() {
        assertFalse(AutoUpdateDecision.shouldStart(
                false, true, false, false, DAY_OLD, NOW, null));
    }

    @Test
    void skipsWhenFreshclamIsMissing() {
        assertFalse(AutoUpdateDecision.shouldStart(
                true, false, false, false, DAY_OLD, NOW, null));
    }

    @Test
    void skipsWhenARunIsBusy() {
        assertFalse(AutoUpdateDecision.shouldStart(
                true, true, true, false, DAY_OLD, NOW, null));
    }

    @Test
    void skipsWhenTodaysAutomaticUpdateWasAlreadyAttempted() {
        assertFalse(AutoUpdateDecision.shouldStart(
                true, true, false, false, DAY_OLD, NOW, LocalDate.of(2026, 12, 31)));
    }

    @Test
    void skipsWhenSignatureDateIsNotYetKnown() {
        assertFalse(AutoUpdateDecision.shouldStart(
                true, true, false, false, null, NOW, null));
    }

    @Test
    void skipsWhenSignaturesAreNewerThanOneDay() {
        SignatureInfo fresh = SignatureInfo.parse(
                "ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
        LocalDateTime sameDay = LocalDateTime.of(2026, 12, 30, 18, 0, 0);
        assertFalse(AutoUpdateDecision.shouldStart(
                true, true, false, false, fresh, sameDay, null));
    }
}
