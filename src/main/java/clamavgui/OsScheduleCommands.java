package clamavgui;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class OsScheduleCommands {
    record Launch(Path javaExecutable, Path jar, Path target) {
        Launch {
            javaExecutable = absolute(javaExecutable);
            jar = absolute(jar);
            target = absolute(target);
        }

        List<String> scanArguments() {
            return List.of(
                    javaExecutable.toString(),
                    "-jar",
                    jar.toString(),
                    "--scan",
                    target.toString());
        }
    }

    private OsScheduleCommands() {
    }

    static List<String> scanArguments(Launch launch) {
        return launch.scanArguments();
    }

    static List<String> macProgramArguments(Launch launch) {
        return scanArguments(launch);
    }

    static List<String> linuxExecArguments(Launch launch) {
        return scanArguments(launch);
    }

    static List<String> macBootstrap(String uid, Path plist) {
        return List.of("launchctl", "bootstrap", "gui/" + uid, absolute(plist).toString());
    }

    static List<String> macBootout(String uid, String label) {
        return List.of("launchctl", "bootout", "gui/" + uid + "/" + label);
    }

    static List<String> windowsCreate(String taskName, Launch launch, String dailyTime) {
        return List.of(
                "schtasks",
                "/Create",
                "/F",
                "/TN",
                taskName,
                "/SC",
                "DAILY",
                "/ST",
                dailyTime,
                "/TR",
                windowsTaskRun(launch));
    }

    static List<String> windowsDelete(String taskName) {
        return List.of("schtasks", "/Delete", "/F", "/TN", taskName);
    }

    static List<String> windowsQuery(String taskName) {
        return List.of("schtasks", "/Query", "/TN", taskName);
    }

    static List<String> linuxDaemonReload() {
        return List.of("systemctl", "--user", "daemon-reload");
    }

    static List<String> linuxEnable(String timerUnit) {
        return List.of("systemctl", "--user", "enable", "--now", timerUnit);
    }

    static List<String> linuxDisable(String timerUnit) {
        return List.of("systemctl", "--user", "disable", "--now", timerUnit);
    }

    static String windowsTaskRun(Launch launch) {
        List<String> arguments = scanArguments(launch);
        StringBuilder command = new StringBuilder();
        for (int i = 0; i < arguments.size(); i++) {
            if (i > 0) {
                command.append(' ');
            }
            command.append(quoteWindows(arguments.get(i)));
        }
        return command.toString();
    }

    static String macPlist(String label, Launch launch, String dailyTime) {
        int hour = hour(dailyTime);
        int minute = minute(dailyTime);
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" ");
        xml.append("\"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n");
        xml.append("<plist version=\"1.0\">\n<dict>\n");
        xml.append("  <key>Label</key>\n  <string>").append(escapeXml(label)).append("</string>\n");
        xml.append("  <key>ProgramArguments</key>\n  <array>\n");
        for (String argument : macProgramArguments(launch)) {
            xml.append("    <string>").append(escapeXml(argument)).append("</string>\n");
        }
        xml.append("  </array>\n");
        xml.append("  <key>StartCalendarInterval</key>\n  <dict>\n");
        xml.append("    <key>Hour</key>\n    <integer>").append(hour).append("</integer>\n");
        xml.append("    <key>Minute</key>\n    <integer>").append(minute).append("</integer>\n");
        xml.append("  </dict>\n");
        xml.append("  <key>RunAtLoad</key>\n  <false/>\n");
        xml.append("</dict>\n</plist>\n");
        return xml.toString();
    }

    static String linuxService(Launch launch) {
        StringBuilder exec = new StringBuilder();
        List<String> arguments = linuxExecArguments(launch);
        for (int i = 0; i < arguments.size(); i++) {
            if (i > 0) {
                exec.append(' ');
            }
            exec.append(quoteSystemd(arguments.get(i)));
        }
        return """
                [Unit]
                Description=ClamAV GUI daily scan

                [Service]
                Type=oneshot
                ExecStart=%s
                """.formatted(exec);
    }

    static String linuxTimer(String dailyTime) {
        return """
                [Unit]
                Description=ClamAV GUI daily scan timer

                [Timer]
                OnCalendar=*-*-* %s:00
                Persistent=true

                [Install]
                WantedBy=timers.target
                """.formatted(dailyTime);
    }

    static String currentOsFamily() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("mac")) {
            return "mac";
        }
        return "linux";
    }

    private static Path absolute(Path path) {
        return Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    private static int hour(String dailyTime) {
        return Integer.parseInt(dailyTime.substring(0, 2));
    }

    private static int minute(String dailyTime) {
        return Integer.parseInt(dailyTime.substring(3, 5));
    }

    private static String quoteWindows(String value) {
        if (value.indexOf(' ') < 0 && value.indexOf('\t') < 0 && value.indexOf('"') < 0) {
            return value;
        }
        return '"' + value.replace("\"", "\\\"") + '"';
    }

    private static String quoteSystemd(String value) {
        String escaped = value.replace("%", "%%").replace("\\", "\\\\").replace("\"", "\\\"");
        return '"' + escaped + '"';
    }

    static String escapeXml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
