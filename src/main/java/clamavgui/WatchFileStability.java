package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

final class WatchFileStability {
    static final long QUIET_MS = 400;
    static final long TIMEOUT_MS = 8_000;
    static final long POLL_MS = 150;

    private WatchFileStability() {
    }

    record Observation(long size, FileTime modified) {
    }

    record Result(boolean disappeared, boolean stable, Observation observation) {
    }

    static Result await(Path file) {
        return await(file, QUIET_MS, TIMEOUT_MS, POLL_MS);
    }

    static Result await(Path file, long quietMs, long timeoutMs, long pollMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Observation last = read(file);
        if (last == null) {
            return new Result(true, false, null);
        }
        long sameSince = System.currentTimeMillis();
        while (System.currentTimeMillis() < deadline) {
            sleep(pollMs);
            Observation current = read(file);
            if (current == null) {
                return new Result(true, false, last);
            }
            if (same(last, current)) {
                if (System.currentTimeMillis() - sameSince >= quietMs) {
                    return new Result(false, true, current);
                }
            } else {
                last = current;
                sameSince = System.currentTimeMillis();
            }
        }
        Observation latest = read(file);
        if (latest == null) {
            return new Result(true, false, last);
        }
        return new Result(false, same(last, latest), latest);
    }

    private static boolean same(Observation left, Observation right) {
        return left.size() == right.size() && left.modified().equals(right.modified());
    }

    private static Observation read(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                return null;
            }
            return new Observation(Files.size(file), Files.getLastModifiedTime(file));
        } catch (IOException e) {
            return null;
        }
    }

    private static void sleep(long pollMs) {
        try {
            Thread.sleep(pollMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
