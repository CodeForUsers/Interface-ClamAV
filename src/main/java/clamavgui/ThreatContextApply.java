package clamavgui;

import java.util.List;
import javax.swing.SwingWorker;

/** Guards and row resolution for CIRCL context updates on the threat table. */
final class ThreatContextApply {
    private ThreatContextApply() {
    }

    static int rowIndexForIdentity(List<?> liveRows, Object rowIdentity) {
        for (int i = 0; i < liveRows.size(); i++) {
            if (liveRows.get(i) == rowIdentity) {
                return i;
            }
        }
        return -1;
    }

    static boolean shouldApplyContext(SwingWorker<?, ?> worker, SwingWorker<?, ?> activeContextWorker) {
        return worker != null
                && !worker.isCancelled()
                && worker == activeContextWorker;
    }
}