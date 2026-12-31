package clamavgui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.SwingUtilities;

public final class App {
    private App() {
    }

    private static void installMessages() {
        try {
            Messages.install(AppLanguage.ES);
            Messages.install(LanguageStore.load());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void main(String[] args) {
        installMessages();
        Theme.use(ThemeStore.load());
        Theme.install();
        Path scanTarget = commandLineScanTarget(args);
        if (scanTarget != null) {
            System.exit(runCommandLineScan(scanTarget));
            return;
        }
        if (hasScanFlagWithoutPath(args)) {
            System.err.println(Messages.get("cli.missingScanPath"));
            System.exit(1);
            return;
        }
        if (relaunchForEmbeddedBrowser(args)) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            WebDesktop desktop = new WebDesktop();
            desktop.open();
        });
    }

    private static boolean relaunchForEmbeddedBrowser(String[] args) {
        if ("1".equals(System.getProperty("clamav.jcef.ready"))) {
            return false;
        }
        Optional<Path> jar = ApplicationJar.runningJar();
        if (jar.isEmpty()) {
            return false;
        }
        List<String> command = new ArrayList<>();
        command.add(ApplicationJar.javaExecutable().toString());
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("mac")) {
            command.add("--add-opens=java.desktop/sun.awt=ALL-UNNAMED");
            command.add("--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED");
            command.add("--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED");
        }
        command.add("-Dclamav.jcef.ready=1");
        command.add("-jar");
        command.add(jar.get().toString());
        if (args != null) {
            command.addAll(List.of(args));
        }
        try {
            Process process = new ProcessBuilder(command).inheritIO().start();
            System.exit(process.waitFor());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean hasScanFlagWithoutPath(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if ("--scan".equals(args[i])) {
                return i + 1 >= args.length;
            }
        }
        return false;
    }

    private static Path commandLineScanTarget(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if ("--scan".equals(args[i])) {
                if (i + 1 >= args.length) {
                    return null;
                }
                return Path.of(args[i + 1]);
            }
        }
        return null;
    }

    static int runCommandLineScan(Path target) {
        if (!Files.exists(target)) {
            System.err.println(Messages.format("cli.pathMissing", target));
            return 1;
        }
        Optional<ClamAvLocator.Tools> tools = ClamAvLocator.find();
        if (tools.isEmpty()) {
            System.err.println(Messages.get("cli.clamAvMissing"));
            return 1;
        }
        Path database = SignatureStore.findDatabase(AppPaths.databaseDir()).orElse(null);
        if (database == null) {
            System.err.println(Messages.get("cli.missingSignatures"));
            return 1;
        }
        if (!claimScheduledScanIfNeeded(target)) {
            return 0;
        }
        Preferences prefs;
        try {
            prefs = PreferencesStore.load();
        } catch (IOException e) {
            prefs = new Preferences("folder", "", 0, "REPORT", "");
        }
        ExclusionRules exclusionRules;
        try {
            exclusionRules = ExclusionRules.parseLines(
                    prefs.exclusions() == null ? "" : prefs.exclusions());
        } catch (IllegalArgumentException e) {
            exclusionRules = new ExclusionRules(List.of(), List.of());
        }
        try {
            Files.createDirectories(AppPaths.rulesDir());
        } catch (IOException ignored) {
        }
        ScanRequest request = new ScanRequest(
                List.of(target),
                database,
                prefs.maxFileSizeMb(),
                ThreatAction.REPORT,
                null,
                exclusionRules.files(),
                exclusionRules.dirs(),
                AppPaths.rulesDir(),
                AppPaths.unofficialDir());
        List<String> command = ClamCommands.scan(tools.get().clamscan(), request);
        System.out.println(String.join(" ", command));
        ProcessSession session = new ProcessSession();
        try {
            int exitCode = session.run(command, tools.get().clamscan().getParent(), System.out::println);
            System.out.println(Messages.format("cli.exitCode", exitCode));
            return exitCode;
        } catch (IOException | InterruptedException e) {
            System.err.println(Messages.format("cli.scanFailed", e.getMessage()));
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    private static boolean claimScheduledScanIfNeeded(Path target) {
        ScanSchedule schedule;
        try {
            schedule = ScheduleStore.load();
        } catch (IOException e) {
            schedule = new ScanSchedule(false, "", "09:00");
        }
        if (!schedule.enabled() || !sameTarget(target, schedule.target())) {
            return true;
        }
        ScheduledRunClaim.Result result = ScheduledRunClaim.claim(AppPaths.dataDir(), LocalDate.now());
        if (result == ScheduledRunClaim.Result.CLAIMED) {
            return true;
        }
        if (result == ScheduledRunClaim.Result.ALREADY) {
            System.out.println(Messages.get("log.scheduledAlreadyRan"));
            return false;
        }
        System.err.println(Messages.get("log.scheduledClaimFailed"));
        return false;
    }

    private static boolean sameTarget(Path left, String right) {
        if (left == null || right == null || right.isBlank()) {
            return false;
        }
        try {
            return left.toAbsolutePath().normalize()
                    .equals(Path.of(right).toAbsolutePath().normalize());
        } catch (Exception e) {
            return false;
        }
    }
}
