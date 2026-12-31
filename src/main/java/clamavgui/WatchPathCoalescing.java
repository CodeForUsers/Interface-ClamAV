package clamavgui;

import java.nio.file.Path;
import java.util.Deque;

final class WatchPathCoalescing {
    private WatchPathCoalescing() {
    }

    static boolean isPathAlreadyTracked(Path path, Path scanning, Deque<Path> queue) {
        return isQueued(path, queue);
    }

    static boolean isCurrentlyScanning(Path path, Path scanning) {
        if (scanning == null) {
            return false;
        }
        return scanning.equals(path.toAbsolutePath().normalize());
    }

    static boolean isQueued(Path path, Deque<Path> queue) {
        Path normalized = path.toAbsolutePath().normalize();
        for (Path queued : queue) {
            if (queued.equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    /**
     * When the window is idle, a newly watched file must not scan ahead of paths already in the queue.
     */
    static boolean prefersQueuedPathsBeforeNewWatchScan(Deque<Path> queue, boolean runBusy) {
        return !runBusy && queue != null && !queue.isEmpty();
    }
}