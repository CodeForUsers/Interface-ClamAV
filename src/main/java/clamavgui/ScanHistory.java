package clamavgui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

final class ScanHistory {
    private static final int MAX_RECORDS = 30;

    private final Path file;

    ScanHistory(Path file) {
        this.file = file;
    }

    static void append(ScanRecord record) throws IOException {
        new ScanHistory(AppPaths.historyFile()).appendRecord(record);
    }

    static List<ScanRecord> list() throws IOException {
        return new ScanHistory(AppPaths.historyFile()).listRecords();
    }

    static ScanRecord lastScan() throws IOException {
        return new ScanHistory(AppPaths.historyFile()).lastScanRecord();
    }

    void appendRecord(ScanRecord record) throws IOException {
        List<ScanRecord> records = readAll();
        records.add(record);
        while (records.size() > MAX_RECORDS) {
            records.removeFirst();
        }
        writeAll(records);
    }

    List<ScanRecord> listRecords() throws IOException {
        List<ScanRecord> records = readAll();
        List<ScanRecord> newestFirst = new ArrayList<>(records);
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    ScanRecord lastScanRecord() throws IOException {
        for (ScanRecord record : listRecords()) {
            if (record.isScan()) {
                return record;
            }
        }
        return null;
    }

    static boolean isLegacySignatureUpdate(String targets) {
        if (targets == null || targets.isBlank()) {
            return false;
        }
        for (AppLanguage language : AppLanguage.values()) {
            try {
                if (targets.equals(catalogValue(language, "history.signatureUpdate"))) {
                    return true;
                }
            } catch (IOException ignored) {
                // A missing catalog cannot hide a scan; the other catalogs still apply.
            }
        }
        return false;
    }

    private static String catalogValue(AppLanguage language, String key) throws IOException {
        String path = "/clamavgui/messages_" + language.resourceSuffix() + ".properties";
        try (InputStream in = ScanHistory.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing message bundle: " + path);
            }
            Properties loaded = new Properties();
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                loaded.load(reader);
            }
            String value = loaded.getProperty(key);
            return value == null ? "" : value;
        }
    }

    private List<ScanRecord> readAll() throws IOException {
        if (!Files.exists(file)) {
            return new ArrayList<>();
        }
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<ScanRecord> records = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            records.add(parseLine(line));
        }
        return records;
    }

    private void writeAll(List<ScanRecord> records) throws IOException {
        Files.createDirectories(file.getParent());
        StringBuilder body = new StringBuilder();
        for (ScanRecord record : records) {
            if (!body.isEmpty()) {
                body.append('\n');
            }
            body.append(formatLine(record));
        }
        if (!body.isEmpty()) {
            body.append('\n');
        }
        Files.writeString(file, body.toString(), StandardCharsets.UTF_8);
    }

    static String formatLine(ScanRecord record) {
        return "{"
                + "\"startedAt\":\"" + escapeJson(record.startedAt()) + "\","
                + "\"targets\":\"" + escapeJson(record.targets()) + "\","
                + "\"exitCode\":" + record.exitCode() + ","
                + "\"threats\":" + record.threats() + ","
                + "\"logFile\":\"" + escapeJson(record.logFile()) + "\","
                + "\"kind\":\"" + escapeJson(record.kind()) + "\""
                + "}";
    }

    private static ScanRecord parseLine(String line) {
        String startedAt = field(line, "startedAt");
        String targets = field(line, "targets");
        int exitCode = intField(line, "exitCode");
        int threats = intField(line, "threats");
        String logFile = field(line, "logFile");
        String kind = field(line, "kind");
        return new ScanRecord(startedAt, targets, exitCode, threats, logFile, kind);
    }

    private static String field(String line, String name) {
        String key = "\"" + name + "\":\"";
        int start = line.indexOf(key);
        if (start < 0) {
            return "";
        }
        start += key.length();
        StringBuilder value = new StringBuilder();
        for (int i = start; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '\\' && i + 1 < line.length()) {
                char next = line.charAt(i + 1);
                if (next == '\\' || next == '"') {
                    value.append(next);
                    i++;
                    continue;
                }
            }
            if (ch == '"') {
                break;
            }
            value.append(ch);
        }
        return value.toString();
    }

    private static int intField(String line, String name) {
        String key = "\"" + name + "\":";
        int start = line.indexOf(key);
        if (start < 0) {
            return 0;
        }
        start += key.length();
        int end = start;
        if (end < line.length() && line.charAt(end) == '-') {
            end++;
        }
        while (end < line.length() && Character.isDigit(line.charAt(end))) {
            end++;
        }
        if (end == start || (end == start + 1 && line.charAt(start) == '-')) {
            return 0;
        }
        return Integer.parseInt(line.substring(start, end));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' || ch == '"') {
                out.append('\\');
            }
            out.append(ch);
        }
        return out.toString();
    }
}