package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingWorker;
import org.junit.jupiter.api.Test;

class ThreatContextApplyTest {
    @Test
    void rowIndexForIdentityUsesReferenceNotPositionAfterRemovals() {
        Object keep = "row-a";
        Object removed = "row-b";
        List<Object> live = new ArrayList<>(List.of(keep, removed));
        assertEquals(0, ThreatContextApply.rowIndexForIdentity(live, keep));
        assertEquals(1, ThreatContextApply.rowIndexForIdentity(live, removed));
        live.remove(removed);
        assertEquals(0, ThreatContextApply.rowIndexForIdentity(live, keep));
        assertEquals(-1, ThreatContextApply.rowIndexForIdentity(live, removed));
    }

    @Test
    void shouldApplyContextRequiresActiveUncancelledWorker() throws Exception {
        SwingWorker<Void, Void> active = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                return null;
            }
        };
        SwingWorker<Void, Void> stale = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                return null;
            }
        };
        assertTrue(ThreatContextApply.shouldApplyContext(active, active));
        assertFalse(ThreatContextApply.shouldApplyContext(stale, active));
        assertFalse(ThreatContextApply.shouldApplyContext(null, active));

        BlockingWorker cancelled = new BlockingWorker();
        cancelled.execute();
        while (!cancelled.entered) {
            Thread.sleep(5);
        }
        cancelled.cancel(true);
        while (!cancelled.isCancelled()) {
            Thread.sleep(5);
        }
        assertFalse(ThreatContextApply.shouldApplyContext(cancelled, cancelled));
        while (!cancelled.isDone()) {
            Thread.sleep(5);
        }
    }

    private static final class BlockingWorker extends SwingWorker<Void, Void> {
        volatile boolean entered;

        @Override
        protected Void doInBackground() throws InterruptedException {
            entered = true;
            while (!isCancelled()) {
                Thread.sleep(10);
            }
            return null;
        }
    }
}