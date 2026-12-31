package clamavgui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class ProcessSession {
    private volatile Process process;
    private volatile boolean cancelled;

    int run(List<String> command, Path workingDirectory, Consumer<String> onLine)
            throws IOException, InterruptedException {
        cancelled = false;
        ProcessBuilder builder = new ProcessBuilder(command);
        EngineLaunch.prepare(builder, command);
        if (workingDirectory != null) {
            builder.directory(workingDirectory.toFile());
        }
        builder.redirectErrorStream(true);
        process = builder.start();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                onLine.accept(line);
            }
        }
        return process.waitFor();
    }

    void cancel() {
        cancelled = true;
        Process current = process;
        if (current == null || !current.isAlive()) {
            return;
        }
        current.destroy();
        try {
            if (!current.waitFor(2, TimeUnit.SECONDS)) {
                current.destroyForcibly();
            }
        } catch (InterruptedException e) {
            current.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }

    boolean isRunning() {
        Process current = process;
        return current != null && current.isAlive();
    }

    boolean wasCancelled() {
        return cancelled;
    }
}
