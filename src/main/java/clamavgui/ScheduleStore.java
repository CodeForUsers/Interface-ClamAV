package clamavgui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;

final class ScheduleStore {
    private static final Pattern DAILY_TIME = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    private final Path file;

    ScheduleStore(Path file) {
        this.file = file;
    }

    static ScanSchedule load() throws IOException {
        return new ScheduleStore(AppPaths.scheduleFile()).loadFromFile();
    }

    void save(ScanSchedule schedule) {
        validateDailyTime(schedule.dailyTime());
        try {
            saveToFile(schedule);
        } catch (IOException e) {
            throw new IllegalStateException(Messages.get("schedule.saveFailed"), e);
        }
    }

    ScanSchedule loadFromFile() throws IOException {
        if (!Files.exists(file)) {
            return defaults();
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        String time = props.getProperty("dailyTime", "09:00");
        if (!DAILY_TIME.matcher(time).matches()) {
            time = "09:00";
        }
        return new ScanSchedule(
                Boolean.parseBoolean(props.getProperty("enabled", "false")),
                props.getProperty("target", ""),
                time);
    }

    private void saveToFile(ScanSchedule schedule) throws IOException {
        Files.createDirectories(file.getParent());
        Properties props = new Properties();
        props.setProperty("enabled", Boolean.toString(schedule.enabled()));
        props.setProperty("target", schedule.target() == null ? "" : schedule.target());
        props.setProperty("dailyTime", schedule.dailyTime());
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            props.store(writer, "ClamAV GUI scan schedule");
        }
    }

    private static ScanSchedule defaults() {
        return new ScanSchedule(false, "", "09:00");
    }

    private static void validateDailyTime(String dailyTime) {
        if (dailyTime == null || !DAILY_TIME.matcher(dailyTime).matches()) {
            throw new IllegalArgumentException("dailyTime must be HH:mm");
        }
    }
}