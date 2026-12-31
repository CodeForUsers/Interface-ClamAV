package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

final class OsScheduleTask {
    static final String DEFAULT_MAC_LABEL = "com.codeforusers.clamav-gui.dailyscan";
    static final String DEFAULT_WINDOWS_TASK = "ClamAV GUI Daily Scan";
    static final String DEFAULT_LINUX_UNIT = "clamav-gui-daily-scan";

    private final String macLabel;
    private final String windowsTask;
    private final String linuxUnit;
    private final Path macPlistDirectory;
    private final Path linuxUnitDirectory;

    OsScheduleTask() {
        this(
                DEFAULT_MAC_LABEL,
                DEFAULT_WINDOWS_TASK,
                DEFAULT_LINUX_UNIT,
                defaultMacPlistDirectory(),
                defaultLinuxUnitDirectory());
    }

    OsScheduleTask(
            String macLabel,
            String windowsTask,
            String linuxUnit,
            Path macPlistDirectory,
            Path linuxUnitDirectory) {
        this.macLabel = macLabel;
        this.windowsTask = windowsTask;
        this.linuxUnit = linuxUnit;
        this.macPlistDirectory = macPlistDirectory;
        this.linuxUnitDirectory = linuxUnitDirectory;
    }

    void sync(ScanSchedule schedule) throws IOException {
        if (schedule == null || !schedule.enabled()) {
            remove();
            return;
        }
        if (schedule.target() == null || schedule.target().isBlank()) {
            throw new IOException(Messages.get("schedule.taskFailed"));
        }
        Optional<Path> jar = ApplicationJar.runningJar();
        if (jar.isEmpty()) {
            throw new JarMissingException();
        }
        Path target = Path.of(schedule.target()).toAbsolutePath().normalize();
        OsScheduleCommands.Launch launch = new OsScheduleCommands.Launch(
                ApplicationJar.javaExecutable(), jar.get(), target);
        register(launch, schedule.dailyTime());
    }

    void register(OsScheduleCommands.Launch launch, String dailyTime) throws IOException {
        switch (OsScheduleCommands.currentOsFamily()) {
            case "windows" -> registerWindows(launch, dailyTime);
            case "mac" -> registerMac(launch, dailyTime);
            default -> registerLinux(launch, dailyTime);
        }
    }

    void remove() throws IOException {
        switch (OsScheduleCommands.currentOsFamily()) {
            case "windows" -> removeWindows();
            case "mac" -> removeMac();
            default -> removeLinux();
        }
    }

    Path macPlistFile() {
        return macPlistDirectory.resolve(macLabel + ".plist");
    }

    private void registerMac(OsScheduleCommands.Launch launch, String dailyTime) throws IOException {
        Files.createDirectories(macPlistDirectory);
        Path plist = macPlistFile();
        Files.writeString(plist, OsScheduleCommands.macPlist(macLabel, launch, dailyTime), StandardCharsets.UTF_8);
        String uid = unixUserId();
        runIgnoringFailure(OsScheduleCommands.macBootout(uid, macLabel));
        runOrThrow(OsScheduleCommands.macBootstrap(uid, plist));
    }

    private void removeMac() throws IOException {
        String uid = unixUserId();
        runIgnoringFailure(OsScheduleCommands.macBootout(uid, macLabel));
        Files.deleteIfExists(macPlistFile());
    }

    private void registerWindows(OsScheduleCommands.Launch launch, String dailyTime) throws IOException {
        runOrThrow(OsScheduleCommands.windowsCreate(windowsTask, launch, dailyTime));
    }

    private void removeWindows() throws IOException {
        CommandResult result = run(OsScheduleCommands.windowsDelete(windowsTask));
        if (result.exitCode == 0 || looksMissing(result.output)) {
            return;
        }
        CommandResult query = run(OsScheduleCommands.windowsQuery(windowsTask));
        if (query.exitCode != 0) {
            return;
        }
        throw new IOException(result.output);
    }

    private void registerLinux(OsScheduleCommands.Launch launch, String dailyTime) throws IOException {
        Files.createDirectories(linuxUnitDirectory);
        Path service = linuxUnitDirectory.resolve(linuxUnit + ".service");
        Path timer = linuxUnitDirectory.resolve(linuxUnit + ".timer");
        Files.writeString(service, OsScheduleCommands.linuxService(launch), StandardCharsets.UTF_8);
        Files.writeString(timer, OsScheduleCommands.linuxTimer(dailyTime), StandardCharsets.UTF_8);
        runOrThrow(OsScheduleCommands.linuxDaemonReload());
        runOrThrow(OsScheduleCommands.linuxEnable(linuxUnit + ".timer"));
    }

    private void removeLinux() throws IOException {
        runIgnoringFailure(OsScheduleCommands.linuxDisable(linuxUnit + ".timer"));
        Files.deleteIfExists(linuxUnitDirectory.resolve(linuxUnit + ".service"));
        Files.deleteIfExists(linuxUnitDirectory.resolve(linuxUnit + ".timer"));
        runIgnoringFailure(OsScheduleCommands.linuxDaemonReload());
    }

    private static void runOrThrow(List<String> command) throws IOException {
        CommandResult result = run(command);
        if (result.exitCode != 0) {
            throw new IOException(result.output.isBlank() ? command.getFirst() : result.output);
        }
    }

    private static void runIgnoringFailure(List<String> command) {
        try {
            run(command);
        } catch (IOException ignored) {
        }
    }

    private static CommandResult run(List<String> command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output;
        try {
            output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("scheduler command timed out");
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        return new CommandResult(process.exitValue(), output == null ? "" : output.trim());
    }

    private static boolean looksMissing(String output) {
        if (output == null) {
            return false;
        }
        String lower = output.toLowerCase();
        return lower.contains("cannot find")
                || lower.contains("cannot find the file")
                || lower.contains("no se encuentra")
                || lower.contains("does not exist")
                || lower.contains("nicht gefunden");
    }

    static String unixUserId() throws IOException {
        try {
            Object uid = Files.getAttribute(Path.of(System.getProperty("user.home")), "unix:uid");
            return uid.toString();
        } catch (Exception e) {
            throw new IOException("Could not read the user id", e);
        }
    }

    private static Path defaultMacPlistDirectory() {
        return Path.of(System.getProperty("user.home"), "Library", "LaunchAgents");
    }

    private static Path defaultLinuxUnitDirectory() {
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path config = xdg == null || xdg.isBlank()
                ? Path.of(System.getProperty("user.home"), ".config")
                : Path.of(xdg);
        return config.resolve("systemd").resolve("user");
    }

    static final class JarMissingException extends IOException {
        JarMissingException() {
            super(Messages.get("schedule.jarMissing"));
        }
    }

    private record CommandResult(int exitCode, String output) {
    }
}
