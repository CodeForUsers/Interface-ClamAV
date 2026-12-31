package clamavgui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record SignatureInfo(String engine, String dailyVersion, LocalDateTime dailyDate) {
    private static final Pattern VERSION = Pattern.compile(
            "^ClamAV ([^/]+)/([^/]+)/(.+)$");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es"));

    static SignatureInfo parse(String versionLine) {
        String normalized = versionLine.trim().replaceAll("\\s+", " ");
        Matcher matcher = VERSION.matcher(normalized);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Unexpected ClamAV version line: " + versionLine);
        }
        return new SignatureInfo(
                matcher.group(1),
                matcher.group(2),
                LocalDateTime.parse(matcher.group(3), DATE));
    }

    boolean stale(LocalDateTime now, int maxAgeDays) {
        return now.isAfter(dailyDate.plusDays(maxAgeDays));
    }

    String formatDailyDateSpanish() {
        return formatDailyDate(Locale.forLanguageTag("es"));
    }

    String formatDailyDate(Locale locale) {
        DateTimeFormatter display = locale == null
                ? DISPLAY_DATE
                : DateTimeFormatter.ofPattern("d MMM yyyy", locale);
        String formatted = dailyDate.toLocalDate().format(display);
        return formatted.replace(".", "");
    }
}