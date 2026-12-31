package clamavgui;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.function.Consumer;

final class FolderWatch implements AutoCloseable {
    private final WatchService service;
    private Thread thread;
    private volatile boolean closed;

    private FolderWatch(WatchService service) {
        this.service = service;
    }

    static FolderWatch start(Path directory, Consumer<Path> callback) throws IOException {
        Path watchDir = directory.toAbsolutePath().normalize();
        WatchService service = FileSystems.getDefault().newWatchService();
        watchDir.register(service, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY);
        FolderWatch watch = new FolderWatch(service);
        watch.thread = Thread.ofPlatform().daemon(true).name("folder-watch")
                .start(() -> watch.pollLoop(watchDir, callback));
        return watch;
    }

    private void pollLoop(Path watchDir, Consumer<Path> callback) {
        while (!closed) {
            WatchKey key;
            try {
                key = service.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ClosedWatchServiceException e) {
                break;
            }
            try {
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                        continue;
                    }
                    @SuppressWarnings("unchecked")
                    WatchEvent<Path> pathEvent = (WatchEvent<Path>) event;
                    Path name = pathEvent.context();
                    Path resolved = watchDir.resolve(name).normalize();
                    if (!Files.isRegularFile(resolved)) {
                        continue;
                    }
                    if (isIgnoredAppWrite(resolved)) {
                        continue;
                    }
                    callback.accept(resolved);
                }
            } finally {
                if (!key.reset()) {
                    break;
                }
            }
        }
    }

    static boolean isIgnoredAppWrite(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        if (matches(absolute, AppPaths.logFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.historyFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.preferencesFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.scheduleFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.autoUpdateFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.autoUpdateAttemptFile())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.scheduledClaimsDir())) {
            return true;
        }
        if (matches(absolute, AppPaths.configFile())) {
            return true;
        }
        if (matches(absolute, AppPaths.fangfrischConfig())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.historyDir())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.quarantineDir())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.databaseDir())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.rulesDir())) {
            return true;
        }
        if (isUnder(absolute, AppPaths.unofficialDir())) {
            return true;
        }
        return false;
    }

    private static boolean matches(Path path, Path candidate) {
        return path.equals(candidate.toAbsolutePath().normalize());
    }

    private static boolean isUnder(Path path, Path directory) {
        Path base = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(base)) {
            return false;
        }
        return path.startsWith(base);
    }

    @Override
    public void close() {
        closed = true;
        try {
            service.close();
        } catch (IOException ignored) {
            // Best effort shutdown.
        }
        if (thread != null) {
            thread.interrupt();
        }
    }
}