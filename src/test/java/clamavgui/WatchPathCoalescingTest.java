package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WatchPathCoalescingTest {
    @Test
    void doesNotDropAChangeToTheFileCurrentlyScanning(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("drop.txt");
        Path normalized = file.toAbsolutePath().normalize();
        Deque<Path> queue = new ArrayDeque<>();
        assertFalse(WatchPathCoalescing.isPathAlreadyTracked(normalized, normalized, queue));
        assertTrue(WatchPathCoalescing.isCurrentlyScanning(normalized, normalized));
    }

    @Test
    void detectsPathAlreadyQueued(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("drop.txt");
        Path normalized = file.toAbsolutePath().normalize();
        Deque<Path> queue = new ArrayDeque<>();
        queue.addLast(normalized);
        assertTrue(WatchPathCoalescing.isPathAlreadyTracked(normalized, null, queue));
    }

    @Test
    void acceptsNewPath(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("drop.txt");
        Path other = temp.resolve("other.txt");
        Deque<Path> queue = new ArrayDeque<>();
        queue.addLast(file.toAbsolutePath().normalize());
        assertFalse(WatchPathCoalescing.isPathAlreadyTracked(
                other.toAbsolutePath().normalize(), null, queue));
    }

    @Test
    void defersNewWatchScanWhenQueueHasPaths(@TempDir Path temp) throws Exception {
        Deque<Path> queue = new ArrayDeque<>();
        queue.addLast(temp.resolve("first.txt").toAbsolutePath().normalize());
        assertTrue(WatchPathCoalescing.prefersQueuedPathsBeforeNewWatchScan(queue, false));
    }

    @Test
    void scansNewWatchPathImmediatelyWhenQueueEmpty() {
        Deque<Path> queue = new ArrayDeque<>();
        assertFalse(WatchPathCoalescing.prefersQueuedPathsBeforeNewWatchScan(queue, false));
    }

    @Test
    void queuesNewWatchPathWhenRunBusyEvenIfQueueNonempty(@TempDir Path temp) throws Exception {
        Deque<Path> queue = new ArrayDeque<>();
        queue.addLast(temp.resolve("first.txt").toAbsolutePath().normalize());
        assertFalse(WatchPathCoalescing.prefersQueuedPathsBeforeNewWatchScan(queue, true));
    }
}
