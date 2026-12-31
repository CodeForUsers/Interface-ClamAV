package clamavgui;

import java.time.LocalDate;
import java.time.LocalDateTime;

final class AutoUpdateDecision {
    private AutoUpdateDecision() {
    }

    static boolean shouldStart(
            boolean automaticUpdatesOn,
            boolean freshclamPresent,
            boolean runBusy,
            boolean signaturesMissing,
            SignatureInfo signatureInfo,
            LocalDateTime now,
            LocalDate lastAttemptDay) {
        if (!automaticUpdatesOn || !freshclamPresent || runBusy) {
            return false;
        }
        if (now == null) {
            return false;
        }
        if (lastAttemptDay != null && lastAttemptDay.equals(now.toLocalDate())) {
            return false;
        }
        if (signaturesMissing) {
            return true;
        }
        if (signatureInfo == null) {
            return false;
        }
        return signatureInfo.stale(now, 1);
    }
}
