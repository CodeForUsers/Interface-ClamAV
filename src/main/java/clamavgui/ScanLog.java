package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

final class ScanLog {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ScanLog() {
    }

    static void write(String contents) throws IOException {
        Path file = AppPaths.logFile();
        Files.createDirectories(file.getParent());
        String body = formatBody(contents);
        Files.writeString(file, body, StandardCharsets.UTF_8);
    }

    static String writeHistory(String contents) throws IOException {
        Path historyDir = AppPaths.historyDir();
        Files.createDirectories(historyDir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path historyFile = historyDir.resolve(stamp + ".log");
        String body = formatBody(contents);
        Files.writeString(historyFile, body, StandardCharsets.UTF_8);
        write(contents);
        return "history/" + stamp + ".log";
    }

    private static String formatBody(String contents) {
        return "ClamAV GUI  " + LocalDateTime.now().format(STAMP) + System.lineSeparator()
                + System.lineSeparator()
                + contents;
    }
}
