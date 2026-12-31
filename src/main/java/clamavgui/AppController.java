package clamavgui;

import java.awt.Desktop;
import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingWorker;
import javax.swing.Timer;

final class AppController {
    private record ThreatRow(Threat threat, QuarantineItem quarantine, String context) {
    }

    private final UiBridge ui;
    private final QuarantineStore quarantineStore = new QuarantineStore(AppPaths.quarantineDir());
    private final ScheduleStore scheduleStore = new ScheduleStore(AppPaths.scheduleFile());
    private final FirewallBackend firewall = FirewallCommands.forCurrentOs();
    private final List<String> logLines = new ArrayList<>();
    private final List<String> scanLines = new ArrayList<>();
    private final List<ThreatRow> threatRows = new ArrayList<>();
    private final List<Path> extraTargets = new ArrayList<>();
    private final Deque<Path> watchQueue = new ArrayDeque<>();
    private final Set<Path> watchRescanAfterCurrent = new LinkedHashSet<>();

    private ClamAvLocator.Tools tools;
    private Path fangfrisch;
    private Path rkhunter;
    private Path lynis;
    private Path database;
    private SignatureInfo lastSignatureInfo;
    private boolean signatureReadFailed;
    private String engineStatus = "";
    private String runStatus = "";
    private String section = AppSection.HOME.id();
    private boolean busy;
    private boolean confirmationOpen;
    private String mode = "folder";
    private String target = "";
    private int maxFileSizeMb;
    private String action = "REPORT";
    private String exclusions = "";
    private boolean useClamd;
    private boolean chosenPathsActive;
    private ThreatAction lastAction = ThreatAction.REPORT;
    private Path lastSessionDir;
    private QuarantineRecorder quarantineRecorder;
    private ProcessSession session;
    private SwingWorker<Integer, String> worker;
    private SwingWorker<String, Void> signatureWorker;
    private SwingWorker<WatchFileStability.Result, Void> watchWaitWorker;
    private LocalDateTime runStartedAt;
    private String lastRunKind = "scan";
    private String scheduledHistoryTarget;
    private String watchHistoryTarget;
    private String homeHistoryTarget;
    private String lastScanResultStatus;
    private FolderWatch folderWatch;
    private Path watchedDirectory;
    private Path watchScanTarget;
    private Path watchPreparingTarget;
    private ThreatAction watchConfirmedAction;
    private Timer scheduleTimer;
    private String lastScheduledRunKey;
    private LocalDate lastStaleNoticeDay;
    private String portsMessage = "";
    private FirewallStatus portsStatus = FirewallStatus.MISSING;
    private final List<FirewallRule> portsRules = new ArrayList<>();
    private final ThreatMapService threatMaps = ThreatMapService.live();
    private boolean threatMapBusy;
    private boolean abuseChRejected;
    private boolean wizardOpen;
    private String wizardStep = "check";
    private String wizardError = "";
    private int wizardProgress;
    private String latestEngineVersion = "";
    private boolean engineUpdateAvailable;
    private boolean engineUpdating;
    private final AtomicBoolean engineCancel = new AtomicBoolean(false);
    private Thread engineThread;

    AppController(UiBridge ui) {
        this.ui = ui;
    }

    void start() {
        loadPreferences();
        ensureRulesDir();
        refreshEnvironment();
        maybeOpenEngineWizard();
        checkEngineUpdate();
        checkScheduledScan();
        maybeAutoUpdate();
        maybeNotifySignaturesStale();
        scheduleTimer = new Timer(60_000, event -> {
            checkScheduledScan();
            maybeAutoUpdate();
            maybeNotifySignaturesStale();
        });
        scheduleTimer.setInitialDelay(60_000);
        scheduleTimer.start();
        publish();
    }

    void stop() {
        stopFolderWatch();
        if (scheduleTimer != null) {
            scheduleTimer.stop();
        }
        if (session != null) {
            session.cancel();
        }
    }

    String handle(String requestJson) {
        Map<String, Object> request = Json.object(Json.parse(requestJson));
        String method = Json.string(request, "method");
        Map<String, Object> params = Json.object(request.get("params"));
        try {
            return switch (method) {
                case "bootstrap" -> Json.stringify(snapshot());
                case "setSection" -> {
                    section = Json.string(params, "section");
                    if ("ports".equals(section)) {
                        refreshPorts(false);
                    }
                    publish();
                    yield ok();
                }
                case "setLanguage" -> setLanguage(Json.string(params, "language"));
                case "setTheme" -> setTheme(Json.string(params, "theme"));
                case "setAutoUpdate" -> setAutoUpdate(Json.bool(params, "enabled"));
                case "saveScanForm" -> {
                    applyScanForm(params);
                    savePreferences();
                    publish();
                    yield ok();
                }
                case "browse" -> browse();
                case "chooseTarget" -> chooseTarget();
                case "dropPaths" -> dropPaths(Json.strings(params, "paths"));
                case "quickScan" -> {
                    startHomeScan(ScanPresets.quickTargets(ScanPresets.currentHome()), true);
                    yield ok();
                }
                case "fullScan" -> {
                    startHomeScan(ScanPresets.fullTargets(ScanPresets.currentHome()), false);
                    yield ok();
                }
                case "startScan" -> {
                    applyScanForm(params);
                    startScan();
                    yield ok();
                }
                case "stop" -> {
                    stopWork();
                    yield ok();
                }
                case "updateSignatures" -> {
                    startUpdate();
                    yield ok();
                }
                case "extraUpdate" -> {
                    startExtraUpdate();
                    yield ok();
                }
                case "rootkitCheck" -> {
                    startRootkitCheck();
                    yield ok();
                }
                case "auditCheck" -> {
                    startAuditCheck();
                    yield ok();
                }
                case "quarantineRestore" -> quarantineRestore(Json.string(params, "id"));
                case "quarantineDelete" -> quarantineDelete(Json.string(params, "id"));
                case "openThreat" -> openThreat(Json.integer(params, "index", -1));
                case "restoreThreat" -> restoreThreat(Json.integer(params, "index", -1));
                case "deleteThreat" -> deleteThreat(Json.integer(params, "index", -1));
                case "openQuarantine" -> openPath(AppPaths.quarantineDir(), "error.openQuarantine");
                case "openData" -> openPath(AppPaths.dataDir(), "error.openData");
                case "openRules" -> openRules();
                case "openLog" -> openLog();
                case "history" -> history();
                case "loadHistory" -> loadHistoryLog(Json.string(params, "logFile"));
                case "about" -> about();
                case "installClamAv" -> openEngineWizard();
                case "closeEngineWizard" -> closeEngineWizard();
                case "confirmEngineInstall" -> startEngineInstall(engineUpdating || "update".equals(wizardStep));
                case "cancelEngineInstall" -> cancelEngineInstall();
                case "updateEngine" -> openEngineUpdate();
                case "portsRefresh" -> {
                    refreshPorts(false);
                    publish();
                    yield ok();
                }
                case "portsRetryAdmin" -> {
                    FirewallCommands.retryReadsWithAdministrator(firewall);
                    refreshPorts(false);
                    publish();
                    yield ok();
                }
                case "portsAdd" -> portsAdd(params);
                case "portsRemove" -> portsRemove(Json.integer(params, "index", -1));
                case "watchStart" -> watchStart();
                case "watchStop" -> {
                    stopFolderWatch();
                    publish();
                    yield ok();
                }
                case "schedule" -> Json.stringify(scheduleMap());
                case "saveSchedule" -> saveSchedule(params);
                case "refreshThreatMap" -> refreshThreatMap(Json.bool(params, "force"));
                case "setRadarToken" -> setRadarToken(Json.string(params, "token"));
                case "clearRadarToken" -> clearRadarToken();
                case "openThreatSource" -> openThreatSource(Json.string(params, "source"));
                case "setAbuseChKey" -> setAbuseChKey(Json.string(params, "key"));
                case "clearAbuseChKey" -> clearAbuseChKey();
                default -> error("unknown");
            };
        } catch (RuntimeException e) {
            ui.alert(Messages.get("status.error"), rootMessage(e));
            return error(rootMessage(e));
        }
    }

    private String setLanguage(String tag) {
        AppLanguage language = AppLanguage.fromTag(tag);
        if (language == null) {
            return error("language");
        }
        try {
            new LanguageStore(AppPaths.languageFile()).save(language);
            Messages.install(language);
        } catch (Exception e) {
            ui.alert(Messages.get("button.about"), Messages.get("language.saveFailed"));
            return error("language");
        }
        refreshEnvironment();
        publish();
        return ok();
    }

    private String setTheme(String tag) {
        AppTheme theme = AppTheme.fromTag(tag);
        if (theme == null) {
            return error("theme");
        }
        try {
            new ThemeStore(AppPaths.themeFile()).save(theme);
            Theme.use(theme);
            Theme.install();
        } catch (RuntimeException e) {
            ui.alert(Messages.get("settings.theme"), Messages.get("theme.saveFailed"));
            return error("theme");
        }
        publish();
        return ok();
    }

    private String setAutoUpdate(boolean enabled) {
        try {
            new AutoUpdateStore(AppPaths.autoUpdateFile()).save(enabled);
        } catch (IllegalStateException e) {
            ui.alert(Messages.get("settings.autoUpdate"), Messages.get("settings.autoUpdateSaveFailed"));
            return error("autoupdate");
        }
        publish();
        return ok();
    }

    private void applyScanForm(Map<String, Object> params) {
        if (params.containsKey("mode")) {
            mode = Json.string(params, "mode");
        }
        if (params.containsKey("target")) {
            target = Json.string(params, "target");
            chosenPathsActive = false;
            extraTargets.clear();
        }
        if (params.containsKey("maxFileSizeMb")) {
            maxFileSizeMb = Math.max(0, Json.integer(params, "maxFileSizeMb", 0));
        }
        if (params.containsKey("action")) {
            action = Json.string(params, "action");
        }
        if (params.containsKey("exclusions")) {
            exclusions = Json.string(params, "exclusions");
        }
        if (params.containsKey("useClamd")) {
            useClamd = Json.bool(params, "useClamd");
        }
        if (params.containsKey("extraTargets")) {
            extraTargets.clear();
            for (String extra : Json.strings(params, "extraTargets")) {
                extraTargets.add(Path.of(extra));
            }
            if (!extraTargets.isEmpty()) {
                chosenPathsActive = true;
            }
        }
    }

    private String browse() {
        boolean files = "file".equals(mode);
        List<Path> chosen = ui.choose(!files && !"drive".equals(mode), true);
        if (chosen.isEmpty() && "file".equals(mode)) {
            chosen = ui.choose(false, true);
        }
        return dropPaths(chosen.stream().map(Path::toString).toList());
    }

    private String chooseTarget() {
        List<Path> chosen = ui.choose(false, false);
        if (chosen.isEmpty()) {
            chosen = ui.choose(true, false);
        }
        String path = chosen.isEmpty() ? "" : chosen.getFirst().toString();
        return Json.stringify(Map.of("ok", true, "path", path));
    }

    private String dropPaths(List<String> paths) {
        if (paths == null || paths.isEmpty() || busy) {
            return ok();
        }
        extraTargets.clear();
        target = paths.getFirst();
        for (int i = 1; i < paths.size(); i++) {
            extraTargets.add(Path.of(paths.get(i)));
        }
        chosenPathsActive = true;
        section = AppSection.SCAN.id();
        ui.showSection(section);
        publish();
        return ok();
    }

    private void startHomeScan(List<Path> targets, boolean quick) {
        if (busy) {
            return;
        }
        if (tools == null) {
            publish();
            return;
        }
        if (targets == null || targets.isEmpty()) {
            if (quick) {
                ui.alert(Messages.get("section.home"), Messages.get("home.quickMissing"));
            }
            return;
        }
        if (database == null) {
            ui.alert(Messages.get("section.home"), Messages.get("status.updateSignatures"));
            return;
        }
        for (Path item : targets) {
            if (!Files.exists(item)) {
                ui.alert(Messages.get("section.home"), Messages.format("error.pathMissing", item));
                return;
            }
        }
        lastRunKind = "scan";
        scheduledHistoryTarget = null;
        watchHistoryTarget = null;
        homeHistoryTarget = ScanPresets.historyLabel(targets);
        section = AppSection.SCAN.id();
        ui.showSection(section);
        runScanOnTargets(targets, ThreatAction.REPORT);
    }

    private void startScan() {
        if (busy || !EngineWizard.scansEnabled(tools != null)) {
            return;
        }
        lastRunKind = "scan";
        scheduledHistoryTarget = null;
        watchHistoryTarget = null;
        homeHistoryTarget = null;
        List<Path> targets = scanTargets();
        if (targets.isEmpty()) {
            ui.alert(Messages.get("section.scan"), Messages.get("error.chooseTarget"));
            return;
        }
        for (Path item : targets) {
            if (!Files.exists(item)) {
                ui.alert(Messages.get("section.scan"), Messages.format("error.pathMissing", item));
                return;
            }
        }
        ThreatAction selected = selectedAction();
        if (!confirmThreatAction(selected)) {
            return;
        }
        if ("drive".equals(mode) && !chosenPathsActive) {
            if (!confirm(Messages.get("confirm.driveScanTitle"), Messages.get("confirm.driveScan"))) {
                return;
            }
        }
        savePreferences();
        runScanOnTargets(targets, selected);
    }

    private List<Path> scanTargets() {
        if (target == null || target.isBlank()) {
            return List.of();
        }
        List<Path> targets = new ArrayList<>();
        targets.add(Path.of(target));
        targets.addAll(extraTargets);
        return targets;
    }

    private ThreatAction selectedAction() {
        return switch (action) {
            case "QUARANTINE" -> ThreatAction.QUARANTINE;
            case "DELETE" -> ThreatAction.DELETE;
            default -> ThreatAction.REPORT;
        };
    }

    private boolean confirmThreatAction(ThreatAction selected) {
        if (selected == ThreatAction.QUARANTINE) {
            return confirm(Messages.get("action.quarantine"), Messages.get("confirm.quarantine"));
        }
        if (selected == ThreatAction.DELETE) {
            return confirm(Messages.get("confirm.deleteTitle"), Messages.get("confirm.delete"));
        }
        return true;
    }

    private boolean confirm(String title, String message) {
        confirmationOpen = true;
        try {
            return ui.confirm(title, message);
        } finally {
            confirmationOpen = false;
        }
    }

    private void runScanOnTargets(List<Path> targets, ThreatAction selected) {
        Path sessionDir = null;
        if (selected == ThreatAction.QUARANTINE) {
            try {
                sessionDir = quarantineStore.sessionDir();
            } catch (IOException e) {
                ui.alert(Messages.get("section.scan"), Messages.format("error.quarantineDir", e.getMessage()));
                processWatchQueue();
                return;
            }
        }
        ExclusionRules exclusionRules;
        try {
            exclusionRules = ExclusionRules.parseLines(exclusions);
        } catch (IllegalArgumentException e) {
            ui.alert(Messages.get("section.scan"), Messages.get("error.invalidExclusion"));
            processWatchQueue();
            return;
        }
        lastAction = selected;
        lastSessionDir = sessionDir;
        boolean watchScan = "watch".equals(lastRunKind) && isWatching();
        if (!watchScan) {
            threatRows.clear();
            lastScanResultStatus = null;
        }
        quarantineRecorder = selected == ThreatAction.QUARANTINE ? new QuarantineRecorder(quarantineStore) : null;
        ScanRequest request = new ScanRequest(
                targets,
                database,
                maxFileSizeMb,
                selected,
                sessionDir,
                exclusionRules.files(),
                exclusionRules.dirs(),
                AppPaths.rulesDir(),
                AppPaths.unofficialDir());
        List<String> command = ClamCommands.windowScan(tools.clamscan(), tools.clamdscan(), useClamd, request);
        Path commandDir = ClamCommands.windowScanWorkingDir(tools.clamscan(), tools.clamdscan(), useClamd, request);
        if ("watch".equals(lastRunKind) && targets.size() == 1) {
            watchScanTarget = targets.getFirst().toAbsolutePath().normalize();
        }
        if (watchScan) {
            appendLog("");
            appendLog(Messages.format("log.watchPrefix", targets.getFirst()));
        }
        runCommand(Messages.get("status.scanning"), command, commandDir, this::finishScan, !watchScan);
    }

    private void startUpdate() {
        if (busy || tools == null || !tools.canUpdate()) {
            return;
        }
        lastRunKind = "update";
        try {
            Path config = DatabaseSetup.ensureConfig();
            Path freshclam = tools.freshclam();
            runCommand(
                    Messages.get("status.updating"),
                    ClamCommands.update(freshclam, config),
                    freshclam.getParent(),
                    this::finishUpdate,
                    true);
        } catch (IOException e) {
            ui.alert(Messages.get("button.update"), Messages.format("error.signatureConfig", e.getMessage()));
        }
    }

    private void startExtraUpdate() {
        if (busy || fangfrisch == null) {
            return;
        }
        lastRunKind = "update";
        try {
            Path config = FangfrischSetup.ensureConfig();
            Path metadataDb = AppPaths.dataDir().resolve("fangfrisch.sqlite");
            List<List<String>> steps = ClamCommands.fangfrischUpdateSteps(fangfrisch, config, metadataDb);
            runFangfrischUpdateSteps(steps, 0, fangfrisch.getParent());
        } catch (IOException e) {
            ui.alert(Messages.get("button.extraUpdate"), Messages.format("error.fangfrischConfig", e.getMessage()));
        }
    }

    private void runFangfrischUpdateSteps(List<List<String>> steps, int index, Path workDir) {
        if (index >= steps.size()) {
            finishUpdate(0);
            return;
        }
        List<String> command = steps.get(index);
        boolean lastStep = index == steps.size() - 1;
        String status = index == 0 && steps.size() > 1
                ? Messages.get("status.fangfrischInit")
                : Messages.get("status.extraUpdating");
        runCommand(status, command, workDir, code -> {
            if (code == 0 && !lastStep) {
                runFangfrischUpdateSteps(steps, index + 1, workDir);
            } else {
                finishUpdate(code);
            }
        }, index == 0);
    }

    private void startRootkitCheck() {
        if (busy || rkhunter == null) {
            return;
        }
        lastRunKind = "hostcheck";
        runCommand(Messages.get("status.rootkits"), HostChecks.command("rkhunter", rkhunter), rkhunter.getParent(), this::finishHostCheck, true);
    }

    private void startAuditCheck() {
        if (busy || lynis == null) {
            return;
        }
        lastRunKind = "hostcheck";
        runCommand(Messages.get("status.auditing"), HostChecks.command("lynis", lynis), lynis.getParent(), this::finishHostCheck, true);
    }

    private void runCommand(String status, List<String> command, Path workDir, java.util.function.IntConsumer onDone, boolean clearLog) {
        runStartedAt = LocalDateTime.now();
        scanLines.clear();
        if (clearLog) {
            logLines.clear();
        } else if (!"watch".equals(lastRunKind)) {
            appendLog("");
        }
        appendLog(String.join(" ", command));
        busy = true;
        runStatus = status;
        session = new ProcessSession();
        publish();
        worker = new SwingWorker<>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return session.run(command, workDir, this::publish);
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) {
                    appendLog(line);
                    scanLines.add(line);
                    recordQuarantineLine(line);
                }
                AppController.this.publish();
            }

            @Override
            protected void done() {
                busy = false;
                int exitCode;
                try {
                    exitCode = get();
                    onDone.accept(exitCode);
                } catch (Exception e) {
                    exitCode = -1;
                    runStatus = Messages.get("status.error");
                    appendLog(Messages.format("log.operationFailed", rootMessage(e)));
                    appendLog(Messages.format("cli.exitCode", exitCode));
                }
                if ("watch".equals(lastRunKind)) {
                    Path finished = watchScanTarget;
                    watchScanTarget = null;
                    if (finished != null && watchRescanAfterCurrent.remove(finished) && folderWatch != null) {
                        if (!WatchPathCoalescing.isQueued(finished, watchQueue)) {
                            watchQueue.addLast(finished);
                        }
                    }
                }
                int threats = isManualOrScheduledScan() ? threatRows.size() : 0;
                recordRunCompletion(exitCode, threats);
                if (isManualOrScheduledScan()) {
                    maybeNotify(Messages.get("notify.scanFinished"), runStatus);
                    if (threats > 0) {
                        maybeNotify(Messages.get("notify.threatFound"), runStatus);
                    }
                }
                if ("update".equals(lastRunKind) && exitCode != 0 && (session == null || !session.wasCancelled())) {
                    maybeNotify(Messages.get("notify.updateFailed"), runStatus);
                }
                if (isWatching()) {
                    processWatchQueue();
                }
                refreshEnvironment();
            }
        };
        worker.execute();
    }

    private void finishScan(int exitCode) {
        flushQuarantineRecords();
        fillThreats();
        if (session != null && session.wasCancelled()) {
            lastScanResultStatus = Messages.get("status.stopped");
            runStatus = lastScanResultStatus;
            appendLog(Messages.get("log.scanStopped"));
            return;
        }
        List<String> snapshot = List.copyOf(scanLines);
        String status = ScanSummary.finishedStatus(exitCode, snapshot);
        lastScanResultStatus = status;
        runStatus = status;
        if (ScanSummary.noFilesScanned(snapshot) && exitCode == 0) {
            appendLog(Messages.get("scan.noFilesLog"));
        }
        appendLog(Messages.format("cli.exitCode", exitCode));
    }

    private void finishUpdate(int exitCode) {
        if (session != null && session.wasCancelled()) {
            runStatus = Messages.get("status.stopped");
            appendLog(Messages.get("log.updateStopped"));
            return;
        }
        database = SignatureStore.findDatabase(AppPaths.databaseDir()).orElse(null);
        if (exitCode == 0) {
            runStatus = database == null ? Messages.get("status.updateNoNew") : Messages.get("status.signaturesUpdated");
        } else {
            runStatus = Messages.get("status.updateFailed");
        }
        appendLog(Messages.format("cli.exitCode", exitCode));
    }

    private void finishHostCheck(int exitCode) {
        if (session != null && session.wasCancelled()) {
            runStatus = Messages.get("status.stopped");
            appendLog(Messages.get("log.checkStopped"));
            return;
        }
        runStatus = exitCode == 0 ? Messages.get("status.checkDone") : Messages.get("status.checkWarnings");
        appendLog(Messages.format("cli.exitCode", exitCode));
    }

    private void recordQuarantineLine(String line) {
        if (quarantineRecorder == null) {
            return;
        }
        int before = quarantineRecorder.failures().size();
        quarantineRecorder.accept(line);
        List<String> failures = quarantineRecorder.failures();
        for (int i = before; i < failures.size(); i++) {
            appendLog(failures.get(i));
        }
    }

    private void fillThreats() {
        boolean accumulate = isWatching() && "watch".equals(lastRunKind);
        if (!accumulate) {
            threatRows.clear();
        }
        for (Threat threat : ThreatParser.parseAll(List.copyOf(scanLines))) {
            QuarantineItem item = null;
            if (lastAction == ThreatAction.QUARANTINE && quarantineRecorder != null) {
                item = quarantineRecorder.itemFor(threat).orElse(null);
                if (item == null) {
                    appendLog(Messages.format("log.clamAvDidNotMove", threat.file()));
                }
            }
            threatRows.add(new ThreatRow(threat, item, ""));
        }
        fillThreatContext();
    }

    private void fillThreatContext() {
        if (threatRows.isEmpty()) {
            return;
        }
        List<ThreatRow> snapshot = List.copyOf(threatRows);
        SwingWorker<Void, Void> contextWorker = new SwingWorker<>() {
            private final ThreatContext threatContext = ThreatContext.live();

            @Override
            protected Void doInBackground() {
                for (int i = 0; i < snapshot.size(); i++) {
                    ThreatRow row = snapshot.get(i);
                    String context = contextFor(row, threatContext);
                    int index = i;
                    javax.swing.SwingUtilities.invokeLater(() -> applyContext(index, row, context));
                }
                if (threatContext.keyRejected()) {
                    abuseChRejected = true;
                    javax.swing.SwingUtilities.invokeLater(AppController.this::publish);
                }
                return null;
            }
        };
        contextWorker.execute();
    }

    private void applyContext(int index, ThreatRow original, String context) {
        if (index < 0 || index >= threatRows.size()) {
            return;
        }
        ThreatRow current = threatRows.get(index);
        if (current.threat().equals(original.threat())) {
            threatRows.set(index, new ThreatRow(current.threat(), current.quarantine(), context));
            publish();
        }
    }

    private static String contextFor(ThreatRow row, ThreatContext threatContext) {
        Path stored = row.quarantine() == null ? null : row.quarantine().stored();
        Path file = ThreatContext.readableFile(row.threat().file(), stored);
        if (file == null || !Files.exists(file)) {
            return Messages.get("context.noMatch");
        }
        return threatContext.describe(file);
    }

    private void flushQuarantineRecords() {
        if (quarantineRecorder != null) {
            quarantineRecorder.recordOutstandingMoves(List.copyOf(scanLines));
        }
    }

    private void stopWork() {
        if (session != null) {
            session.cancel();
        }
        if (worker != null && !worker.isDone()) {
            runStatus = Messages.get("status.stopping");
            publish();
        }
    }

    private String watchStart() {
        if (tools == null) {
            ui.alert(Messages.get("section.protection"), Messages.get("error.installBeforeWatch"));
            return error("watch");
        }
        if (database == null) {
            ui.alert(Messages.get("section.protection"), Messages.get("error.updateBeforeWatch"));
            return error("watch");
        }
        if (folderWatch != null) {
            return ok();
        }
        List<Path> chosen = ui.choose(true, false);
        if (chosen.isEmpty()) {
            return ok();
        }
        Path directory = chosen.getFirst();
        if (!Files.isDirectory(directory)) {
            ui.alert(Messages.get("section.protection"), Messages.get("error.notAFolder"));
            return error("watch");
        }
        ThreatAction selected = selectedAction();
        if (!confirmThreatAction(selected)) {
            return ok();
        }
        if (busy) {
            ui.alert(Messages.get("section.protection"), Messages.get("error.waitBeforeWatch"));
            return error("watch");
        }
        try {
            Path absolute = directory.toAbsolutePath().normalize();
            folderWatch = FolderWatch.start(absolute, path -> javax.swing.SwingUtilities.invokeLater(() -> onWatchedFile(path)));
            watchedDirectory = absolute;
            watchQueue.clear();
            watchScanTarget = null;
            watchPreparingTarget = null;
            watchRescanAfterCurrent.clear();
            watchConfirmedAction = selected;
            lastScanResultStatus = null;
            threatRows.clear();
            logLines.clear();
            runStatus = watchStatusText();
            publish();
            return ok();
        } catch (IOException e) {
            ui.alert(Messages.get("section.protection"), Messages.format("error.watchFailed", e.getMessage()));
            return error("watch");
        }
    }

    private void stopFolderWatch() {
        if (folderWatch != null) {
            folderWatch.close();
            folderWatch = null;
        }
        watchedDirectory = null;
        watchQueue.clear();
        watchScanTarget = null;
        watchPreparingTarget = null;
        watchRescanAfterCurrent.clear();
        watchConfirmedAction = null;
        if (watchWaitWorker != null && !watchWaitWorker.isDone()) {
            watchWaitWorker.cancel(true);
        }
    }

    private void onWatchedFile(Path path) {
        if (folderWatch == null || !Files.isRegularFile(path)) {
            return;
        }
        Path absolute = path.toAbsolutePath().normalize();
        if (WatchPathCoalescing.isCurrentlyScanning(absolute, watchScanTarget)
                || WatchPathCoalescing.isCurrentlyScanning(absolute, watchPreparingTarget)) {
            watchRescanAfterCurrent.add(absolute);
            return;
        }
        if (WatchPathCoalescing.isQueued(absolute, watchQueue)) {
            return;
        }
        if (busy) {
            watchQueue.addLast(absolute);
            return;
        }
        startWatchScan(absolute);
    }

    private void processWatchQueue() {
        if (folderWatch == null || busy) {
            return;
        }
        while (!watchQueue.isEmpty() && !busy) {
            Path next = watchQueue.pollFirst();
            if (next == null) {
                break;
            }
            next = next.toAbsolutePath().normalize();
            if (!Files.isRegularFile(next)) {
                continue;
            }
            startWatchScan(next);
            return;
        }
        if (isWatching() && !busy) {
            runStatus = lastScanResultStatus == null ? watchStatusText() : lastScanResultStatus + " · " + watchStatusText();
            publish();
        }
    }

    private void startWatchScan(Path targetPath) {
        if (tools == null || database == null || folderWatch == null || !Files.exists(targetPath)) {
            processWatchQueue();
            return;
        }
        Path absolute = targetPath.toAbsolutePath().normalize();
        watchPreparingTarget = absolute;
        watchWaitWorker = new SwingWorker<>() {
            @Override
            protected WatchFileStability.Result doInBackground() {
                return WatchFileStability.await(absolute);
            }

            @Override
            protected void done() {
                watchPreparingTarget = null;
                if (isCancelled() || folderWatch == null) {
                    return;
                }
                try {
                    WatchFileStability.Result result = get();
                    if (result.disappeared()) {
                        processWatchQueue();
                        return;
                    }
                    if (!result.stable()) {
                        appendLog(Messages.format("log.fileStillChanging", absolute));
                    }
                } catch (Exception e) {
                    appendLog(Messages.format("log.watchWriteCheckFailed", absolute));
                    processWatchQueue();
                    return;
                }
                if (busy) {
                    if (!WatchPathCoalescing.isQueued(absolute, watchQueue)) {
                        watchQueue.addLast(absolute);
                    }
                    return;
                }
                beginWatchScan(absolute);
            }
        };
        watchWaitWorker.execute();
    }

    private void beginWatchScan(Path targetPath) {
        ThreatAction selected = selectedAction();
        if (isDestructive(selected) && selected != watchConfirmedAction) {
            if (!confirmThreatAction(selected)) {
                processWatchQueue();
                return;
            }
            watchConfirmedAction = selected;
        }
        lastRunKind = "watch";
        scheduledHistoryTarget = null;
        watchHistoryTarget = targetPath.toAbsolutePath().normalize().toString();
        homeHistoryTarget = null;
        runScanOnTargets(List.of(targetPath), selected);
    }

    private void checkScheduledScan() {
        ScanSchedule schedule;
        try {
            schedule = scheduleStore.loadFromFile();
        } catch (IOException e) {
            return;
        }
        if (!schedule.enabled() || busy || confirmationOpen) {
            return;
        }
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        if (!now.equals(schedule.dailyTime())) {
            return;
        }
        String runKey = LocalDate.now() + "|" + now;
        if (runKey.equals(lastScheduledRunKey)) {
            return;
        }
        if (schedule.target() == null || schedule.target().isBlank()) {
            return;
        }
        Path targetPath = Path.of(schedule.target());
        if (!Files.exists(targetPath) || tools == null || database == null) {
            return;
        }
        lastScheduledRunKey = runKey;
        startScheduledScan(targetPath);
    }

    private void startScheduledScan(Path targetPath) {
        lastRunKind = "scheduled";
        scheduledHistoryTarget = targetPath.toString();
        homeHistoryTarget = null;
        try {
            ExclusionRules.parseLines(exclusions);
        } catch (IllegalArgumentException e) {
            appendLog(Messages.get("log.scheduledSkipped"));
            return;
        }
        ScheduledRunClaim.Result claim = ScheduledRunClaim.claim(AppPaths.dataDir(), LocalDate.now());
        if (claim == ScheduledRunClaim.Result.ALREADY) {
            appendLog(Messages.get("log.scheduledAlreadyRan"));
            return;
        }
        if (claim != ScheduledRunClaim.Result.CLAIMED) {
            appendLog(Messages.get("log.scheduledClaimFailed"));
            return;
        }
        lastAction = ThreatAction.REPORT;
        lastSessionDir = null;
        threatRows.clear();
        ScanRequest request;
        try {
            ExclusionRules exclusionRules = ExclusionRules.parseLines(exclusions);
            request = new ScanRequest(
                    List.of(targetPath),
                    database,
                    maxFileSizeMb,
                    ThreatAction.REPORT,
                    null,
                    exclusionRules.files(),
                    exclusionRules.dirs(),
                    AppPaths.rulesDir(),
                    AppPaths.unofficialDir());
        } catch (IllegalArgumentException e) {
            appendLog(Messages.get("log.scheduledSkipped"));
            return;
        }
        runCommand(
                Messages.get("status.scheduled"),
                ClamCommands.scan(tools.clamscan(), request),
                tools.clamscan().getParent(),
                this::finishScan,
                true);
    }

    private String saveSchedule(Map<String, Object> params) {
        ScanSchedule saved = new ScanSchedule(
                Json.bool(params, "enabled"),
                Json.string(params, "target").trim(),
                Json.string(params, "dailyTime").trim());
        try {
            scheduleStore.save(saved);
        } catch (IllegalArgumentException e) {
            ui.alert(Messages.get("schedule.title"), Messages.get("error.invalidTime"));
            return error("time");
        }
        try {
            new OsScheduleTask().sync(saved);
        } catch (OsScheduleTask.JarMissingException e) {
            ui.alert(Messages.get("schedule.title"), Messages.get("schedule.jarMissing"));
        } catch (IOException e) {
            ui.alert(Messages.get("schedule.title"), Messages.get(saved.enabled() ? "schedule.taskFailed" : "schedule.taskRemoveFailed"));
        }
        publish();
        return ok();
    }

    private Map<String, Object> scheduleMap() {
        try {
            ScanSchedule schedule = scheduleStore.loadFromFile();
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("enabled", schedule.enabled());
            map.put("target", schedule.target());
            map.put("dailyTime", schedule.dailyTime());
            return map;
        } catch (IOException e) {
            return Map.of("enabled", false, "target", "", "dailyTime", "09:00");
        }
    }

    private void refreshEnvironment() {
        Optional<ClamAvLocator.Tools> found = ClamAvLocator.find();
        tools = found.orElse(null);
        fangfrisch = ClamAvLocator.findFangfrisch().orElse(null);
        rkhunter = ClamAvLocator.findRkhunter().orElse(null);
        lynis = ClamAvLocator.findLynis().orElse(null);
        database = SignatureStore.findDatabase(AppPaths.databaseDir()).orElse(null);
        if (signatureWorker != null && !signatureWorker.isDone()) {
            signatureWorker.cancel(true);
        }
        if (tools == null) {
            lastSignatureInfo = null;
            signatureReadFailed = false;
            engineStatus = Messages.get("engine.missing");
        } else if (database == null) {
            lastSignatureInfo = null;
            signatureReadFailed = false;
            engineStatus = Messages.get("engine.missingSignatures");
            maybeAutoUpdate();
        } else {
            refreshSignatureStatus();
        }
        if (!busy && (runStatus == null || runStatus.isBlank())) {
            runStatus = tools == null
                    ? Messages.get("status.installClamAv")
                    : database == null ? Messages.get("status.updateSignatures") : Messages.get("status.ready");
        }
        publish();
    }

    private void refreshSignatureStatus() {
        ClamAvLocator.Tools currentTools = tools;
        Path currentDatabase = database;
        signatureWorker = new SwingWorker<>() {
            @Override
            protected String doInBackground() throws Exception {
                ProcessSession versionSession = new ProcessSession();
                String[] versionLine = {null};
                versionSession.run(ClamCommands.version(currentTools.clamscan(), currentDatabase), null, line -> {
                    if (versionLine[0] == null) {
                        versionLine[0] = line;
                    }
                });
                return versionLine[0];
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    String line = get();
                    if (line == null || line.isBlank()) {
                        lastSignatureInfo = null;
                        signatureReadFailed = true;
                        engineStatus = Messages.get("engine.signatureReadFailed");
                    } else {
                        SignatureInfo info = SignatureInfo.parse(line);
                        lastSignatureInfo = info;
                        signatureReadFailed = false;
                        String dateText = info.formatDailyDate(Messages.language().locale());
                        engineStatus = info.stale(LocalDateTime.now(), 7)
                                ? Messages.format("engine.signaturesStale", dateText)
                                : Messages.format("engine.signatures", info.dailyVersion(), dateText);
                        maybeNotifySignaturesStale();
                        maybeAutoUpdate();
                    }
                } catch (Exception e) {
                    lastSignatureInfo = null;
                    signatureReadFailed = true;
                    engineStatus = Messages.get("engine.signatureReadFailed");
                }
                publish();
            }
        };
        signatureWorker.execute();
    }

    private void maybeAutoUpdate() {
        if (tools == null || !tools.canUpdate() || busy) {
            return;
        }
        if (signatureWorker != null && !signatureWorker.isDone() && database != null) {
            return;
        }
        boolean automaticOn = AutoUpdateStore.load();
        LocalDate lastAttempt = AutoUpdateAttempt.load(AppPaths.autoUpdateAttemptFile());
        if (!AutoUpdateDecision.shouldStart(
                automaticOn,
                tools.canUpdate(),
                busy,
                database == null,
                lastSignatureInfo,
                LocalDateTime.now(),
                lastAttempt)) {
            return;
        }
        try {
            AutoUpdateAttempt.record(AppPaths.autoUpdateAttemptFile(), LocalDate.now());
        } catch (IOException e) {
            return;
        }
        startUpdate();
    }

    private void maybeNotifySignaturesStale() {
        if (lastSignatureInfo == null || !lastSignatureInfo.stale(LocalDateTime.now(), 7)) {
            return;
        }
        LocalDate today = LocalDate.now();
        if (today.equals(lastStaleNoticeDay)) {
            return;
        }
        if (ui.focused()) {
            return;
        }
        lastStaleNoticeDay = today;
        maybeNotify(Messages.get("notify.signaturesStale"), engineStatus);
    }

    private void maybeNotify(String title, String body) {
        // Tray notices stay best-effort and never open an administrator dialog.
        if (ui.focused()) {
            return;
        }
        try {
            if (!java.awt.SystemTray.isSupported()) {
                return;
            }
            java.awt.SystemTray tray = java.awt.SystemTray.getSystemTray();
            java.awt.TrayIcon icon = new java.awt.TrayIcon(new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB), "ClamAV");
            icon.setImageAutoSize(true);
            tray.add(icon);
            icon.displayMessage(title, body, java.awt.TrayIcon.MessageType.INFO);
            Timer remover = new Timer(5000, event -> {
                tray.remove(icon);
                ((Timer) event.getSource()).stop();
            });
            remover.setRepeats(false);
            remover.start();
        } catch (Exception ignored) {
            // The status line remains the notice.
        }
    }

    private void refreshPorts(boolean adminAlreadyTried) {
        portsRules.clear();
        try {
            portsStatus = firewall.status();
        } catch (Exception e) {
            portsStatus = FirewallStatus.MISSING;
            portsMessage = Messages.get("home.firewallMissing");
            return;
        }
        portsMessage = firewallText(portsStatus);
        if (portsStatus != FirewallStatus.READY) {
            return;
        }
        try {
            portsRules.addAll(firewall.listInbound());
            portsMessage = "";
        } catch (Exception e) {
            portsMessage = Messages.format("ports.commandFailed", e.getMessage() == null ? "" : e.getMessage());
        }
    }

    private String portsAdd(Map<String, Object> params) {
        List<FirewallRule> parsed;
        try {
            parsed = PortRuleForm.parse(
                    Json.string(params, "name"),
                    Json.string(params, "portFrom"),
                    Json.string(params, "portTo"),
                    Json.string(params, "protocol"),
                    Json.string(params, "action"));
        } catch (IllegalArgumentException e) {
            ui.alert(Messages.get("ports.add"), Messages.get(e.getMessage()));
            return error("ports");
        }
        String confirmation = PortsPanel.confirmationForAdd(parsed);
        if (!confirm(Messages.get("ports.confirmAddTitle"), confirmation)) {
            return ok();
        }
        try {
            for (FirewallRule rule : parsed) {
                firewall.add(rule);
            }
        } catch (Exception e) {
            ui.alert(Messages.get("ports.add"), Messages.format("ports.commandFailed", rootMessage(e)));
        }
        refreshPorts(false);
        publish();
        return ok();
    }

    private String portsRemove(int index) {
        if (index < 0 || index >= portsRules.size()) {
            return error("ports");
        }
        FirewallRule rule = portsRules.get(index);
        if (!rule.removable()) {
            return error("ports");
        }
        if (!confirm(Messages.get("ports.confirmRemoveTitle"), PortsPanel.confirmationForRemove(rule))) {
            return ok();
        }
        try {
            firewall.remove(rule);
        } catch (Exception e) {
            ui.alert(Messages.get("ports.remove"), Messages.format("ports.commandFailed", rootMessage(e)));
        }
        refreshPorts(false);
        publish();
        return ok();
    }

    private String quarantineRestore(String id) {
        QuarantineItem item = findQuarantine(id);
        if (item == null) {
            return error("quarantine");
        }
        try {
            quarantineStore.restore(item);
        } catch (IOException e) {
            ui.alert(Messages.get("section.quarantine"), Messages.format("error.restoreFailed", e.getMessage()));
        }
        publish();
        return ok();
    }

    private String quarantineDelete(String id) {
        QuarantineItem item = findQuarantine(id);
        if (item == null) {
            return error("quarantine");
        }
        if (!confirm(Messages.get("button.deleteQuarantine"), Messages.get("confirm.deleteQuarantine"))) {
            return ok();
        }
        try {
            quarantineStore.delete(item);
        } catch (IOException e) {
            ui.alert(Messages.get("section.quarantine"), Messages.format("error.deleteQuarantine", e.getMessage()));
        }
        publish();
        return ok();
    }

    private String openThreat(int index) {
        ThreatRow row = threatAt(index);
        if (row == null) {
            return error("threat");
        }
        Path folder;
        if (row.quarantine() != null) {
            folder = row.quarantine().stored().getParent();
            if (folder == null) {
                folder = AppPaths.quarantineDir();
            }
        } else {
            folder = row.threat().file().getParent();
        }
        if (folder == null) {
            ui.alert(Messages.get("section.scan"), Messages.get("error.openFolder"));
            return error("open");
        }
        return openPath(folder, "error.openFolder");
    }

    private String restoreThreat(int index) {
        ThreatRow row = threatAt(index);
        if (row == null || row.quarantine() == null) {
            return error("threat");
        }
        try {
            quarantineStore.restore(row.quarantine());
            threatRows.remove(index);
        } catch (IOException e) {
            ui.alert(Messages.get("section.scan"), Messages.format("error.restoreFailed", e.getMessage()));
            return error("quarantine");
        }
        publish();
        return ok();
    }

    private String deleteThreat(int index) {
        ThreatRow row = threatAt(index);
        if (row == null || row.quarantine() == null) {
            return error("threat");
        }
        if (!confirm(Messages.get("button.deleteQuarantine"), Messages.get("confirm.deleteQuarantine"))) {
            return ok();
        }
        try {
            quarantineStore.delete(row.quarantine());
            threatRows.remove(index);
        } catch (IOException e) {
            ui.alert(Messages.get("section.scan"), Messages.format("error.deleteQuarantine", e.getMessage()));
            return error("quarantine");
        }
        publish();
        return ok();
    }

    private ThreatRow threatAt(int index) {
        if (index < 0 || index >= threatRows.size()) {
            return null;
        }
        return threatRows.get(index);
    }

    boolean needsQuarantineCloseWait() {
        return lastAction == ThreatAction.QUARANTINE && worker != null && !worker.isDone();
    }

    void flushAndStop() {
        flushQuarantineRecords();
        stop();
    }

    private QuarantineItem findQuarantine(String id) {
        try {
            for (QuarantineItem item : quarantineStore.list()) {
                if (item.id().equals(id)) {
                    return item;
                }
            }
        } catch (IOException e) {
            ui.alert(Messages.get("section.quarantine"), Messages.get("error.readQuarantine"));
        }
        return null;
    }

    private String history() {
        try {
            List<ScanRecord> records = ScanHistory.list();
            if (records.isEmpty()) {
                ui.alert(Messages.get("button.history"), Messages.get("error.noHistory"));
                return error("history");
            }
            List<Map<String, Object>> items = new ArrayList<>();
            for (ScanRecord record : records) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("label", Messages.format("history.entry", record.startedAt(), record.targets(), record.threats()));
                item.put("logFile", record.logFile());
                items.add(item);
            }
            return Json.stringify(Map.of("ok", true, "records", items));
        } catch (IOException e) {
            ui.alert(Messages.get("button.history"), Messages.get("error.historyRead"));
            return error("history");
        }
    }

    String loadHistoryLog(String logFile) {
        try {
            Path logPath = AppPaths.dataDir().resolve(logFile);
            if (!Files.exists(logPath)) {
                ui.alert(Messages.get("button.history"), Messages.get("error.historyLogMissing"));
                return error("history");
            }
            logLines.clear();
            for (String line : Files.readString(logPath).split("\n", -1)) {
                logLines.add(line);
            }
            section = AppSection.SCAN.id();
            ui.showSection(section);
            publish();
            return ok();
        } catch (IOException e) {
            ui.alert(Messages.get("button.history"), Messages.get("error.historyRead"));
            return error("history");
        }
    }

    private String about() {
        String engine = tools == null ? Messages.get("engine.notFound") : tools.clamscan().toString();
        ui.alert(Messages.get("button.about"), Messages.format("about.body", engine));
        return ok();
    }

    private void maybeOpenEngineWizard() {
        if (EngineWizard.shouldOpen(EngineStore.wizardSeen(), tools != null)) {
            openEngineWizard();
        }
    }

    private String openEngineWizard() {
        wizardOpen = true;
        wizardError = "";
        wizardProgress = 0;
        engineUpdating = false;
        wizardStep = tools != null ? "found" : "confirm";
        publish();
        loadLatestVersion();
        return ok();
    }

    private String closeEngineWizard() {
        if ("progress".equals(wizardStep)) {
            engineCancel.set(true);
        }
        wizardOpen = false;
        try {
            EngineStore.markWizardSeen();
        } catch (IOException ignored) {
        }
        publish();
        return ok();
    }

    private String cancelEngineInstall() {
        engineCancel.set(true);
        wizardStep = engineUpdating ? "update" : "confirm";
        wizardError = Messages.get("wizard.cancelled");
        wizardProgress = 0;
        publish();
        return ok();
    }

    private String openEngineUpdate() {
        if (tools == null || !EngineStore.usingPrivateCopy(tools.clamscan())) {
            return error("engine");
        }
        wizardOpen = true;
        wizardError = "";
        wizardProgress = 0;
        wizardStep = "update";
        engineUpdating = true;
        publish();
        loadLatestVersion();
        return ok();
    }

    private String startEngineInstall(boolean update) {
        if (engineThread != null && engineThread.isAlive()) {
            return ok();
        }
        if (update && (tools == null || !EngineStore.usingPrivateCopy(tools.clamscan()))) {
            return error("engine");
        }
        engineCancel.set(false);
        engineUpdating = update;
        wizardOpen = true;
        wizardStep = "progress";
        wizardError = "";
        wizardProgress = 0;
        busy = true;
        publish();
        engineThread = new Thread(() -> installEngine(update), "clamav-engine");
        engineThread.setDaemon(true);
        engineThread.start();
        return ok();
    }

    private void installEngine(boolean update) {
        Path work = AppPaths.dataDir().resolve("engine-download");
        try {
            EngineInstaller.deleteTree(work);
            Files.createDirectories(work);
            EngineRelease release = EngineRelease.latest();
            latestEngineVersion = release.version();
            String fileName = EnginePackages.currentFileName(release.version());
            String packageUrl = release.assetUrl(fileName);
            String signatureUrl = release.assetUrl(fileName + ".sig");
            if (packageUrl.isBlank() || signatureUrl.isBlank()) {
                throw new IOException("asset");
            }
            Path archive = work.resolve(fileName);
            Path signature = work.resolve(fileName + ".sig");
            EngineDownload.fetch(packageUrl, archive, engineCancel, percent -> publishProgress(percent / 2));
            EngineDownload.fetch(signatureUrl, signature, engineCancel, percent -> publishProgress(50 + percent / 2));
            if (!EngineSignature.verify(archive, signature, EngineSignature.bundledKey())) {
                Files.deleteIfExists(archive);
                Files.deleteIfExists(signature);
                throw new IOException("signature");
            }
            publishProgress(100);
            EngineInstaller.installArchive(archive, AppPaths.engineDir(), release.version(), engineCancel);
            DatabaseSetup.ensureConfig();
            EngineInstaller.deleteTree(work);
            javax.swing.SwingUtilities.invokeLater(() -> {
                busy = false;
                wizardOpen = true;
                wizardStep = "done";
                wizardError = "";
                refreshEnvironment();
                checkEngineUpdate();
            });
        } catch (Exception e) {
            try {
                EngineInstaller.deleteTree(work);
            } catch (IOException ignored) {
            }
            javax.swing.SwingUtilities.invokeLater(() -> {
                busy = false;
                if (engineCancel.get()) {
                    wizardStep = engineUpdating ? "update" : "confirm";
                    wizardError = Messages.get("wizard.cancelled");
                } else {
                    wizardStep = "error";
                    wizardError = Messages.get(errorKey(e));
                }
                wizardProgress = 0;
                publish();
            });
        }
    }

    private void publishProgress(int percent) {
        javax.swing.SwingUtilities.invokeLater(() -> {
            wizardProgress = percent;
            publish();
        });
    }

    private static String errorKey(Exception error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("signature")) {
            return "wizard.errorSignature";
        }
        if (message.contains("cancelled")) {
            return "wizard.cancelled";
        }
        if (message.contains("clamscan") || message.contains("package") || message.contains("path")) {
            return "wizard.errorExtract";
        }
        return "wizard.errorDownload";
    }

    private void loadLatestVersion() {
        Thread thread = new Thread(() -> {
            try {
                EngineRelease release = EngineRelease.latest();
                javax.swing.SwingUtilities.invokeLater(() -> {
                    latestEngineVersion = release.version();
                    publish();
                });
            } catch (Exception ignored) {
            }
        }, "clamav-release");
        thread.setDaemon(true);
        thread.start();
    }

    private void checkEngineUpdate() {
        if (tools == null || !EngineStore.usingPrivateCopy(tools.clamscan())) {
            engineUpdateAvailable = false;
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                EngineRelease release = EngineRelease.latest();
                boolean newer = release.newerThan(EngineStore.installedVersion());
                javax.swing.SwingUtilities.invokeLater(() -> {
                    latestEngineVersion = release.version();
                    engineUpdateAvailable = newer;
                    publish();
                });
            } catch (Exception ignored) {
            }
        }, "clamav-engine-update");
        thread.setDaemon(true);
        thread.start();
    }

    private String openDownloads() {
        try {
            Desktop.getDesktop().browse(URI.create("https://www.clamav.net/downloads"));
            return ok();
        } catch (Exception e) {
            ui.alert(Messages.get("button.installClamAv"), Messages.get("error.openDownloads"));
            return error("downloads");
        }
    }

    private String openRules() {
        try {
            Files.createDirectories(AppPaths.rulesDir());
        } catch (IOException e) {
            ui.alert(Messages.get("button.rules"), Messages.get("error.cannotOpenRules"));
            return error("rules");
        }
        return openPath(AppPaths.rulesDir(), "error.openRules");
    }

    private String openLog() {
        if (!Files.exists(AppPaths.logFile())) {
            ui.alert(Messages.get("button.log"), Messages.get("error.noLog"));
            return error("log");
        }
        return openPath(AppPaths.logFile(), "error.openLog");
    }

    private String openPath(Path path, String errorKey) {
        try {
            Files.createDirectories(path.getParent() == null ? path : (Files.isDirectory(path) ? path : path.getParent()));
            if (Files.isDirectory(path)) {
                Files.createDirectories(path);
            }
            Desktop.getDesktop().open(path.toFile());
            return ok();
        } catch (Exception e) {
            ui.alert(Messages.get("status.error"), Messages.get(errorKey));
            return error("open");
        }
    }

    private void recordRunCompletion(int exitCode, int threats) {
        try {
            savePreferences();
            String transcript = String.join("\n", logLines);
            ScanLog.write(transcript);
            String logFile = ScanLog.writeHistory(transcript);
            String targets = "update".equals(lastRunKind)
                    ? Messages.get("history.signatureUpdate")
                    : "scheduled".equals(lastRunKind) && scheduledHistoryTarget != null
                            ? scheduledHistoryTarget
                            : "watch".equals(lastRunKind) && watchHistoryTarget != null
                                    ? watchHistoryTarget
                                    : "scan".equals(lastRunKind) && homeHistoryTarget != null
                                            ? homeHistoryTarget
                                            : target;
            String startedAt = runStartedAt == null
                    ? LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    : runStartedAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            ScanHistory.append(new ScanRecord(startedAt, targets, exitCode, threats, logFile, lastRunKind));
        } catch (IOException e) {
            appendLog(Messages.format("log.historySaveFailed", e.getMessage()));
        }
    }

    private void loadPreferences() {
        try {
            Preferences prefs = PreferencesStore.load();
            mode = prefs.mode() == null ? "folder" : prefs.mode();
            target = prefs.target() == null ? "" : prefs.target();
            maxFileSizeMb = prefs.maxFileSizeMb();
            action = prefs.action() == null ? "REPORT" : prefs.action();
            exclusions = prefs.exclusions() == null ? "" : prefs.exclusions();
        } catch (IOException ignored) {
            // Keep defaults.
        }
    }

    private void savePreferences() {
        try {
            PreferencesStore.save(new Preferences(mode, target, maxFileSizeMb, action, exclusions));
        } catch (IOException ignored) {
            // The scan can continue without saving the form.
        }
    }

    private void ensureRulesDir() {
        try {
            Files.createDirectories(AppPaths.rulesDir());
        } catch (IOException ignored) {
            // YARA stays optional.
        }
    }

    private void publish() {
        ui.publish(Json.stringify(snapshot()));
    }

    private Map<String, Object> snapshot() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("section", section);
        state.put("language", Messages.language().tag());
        state.put("theme", resolvedTheme());
        state.put("themeChoice", Theme.choice().tag());
        state.put("messages", Messages.catalog());
        state.put("engineStatus", engineStatus);
        state.put("runStatus", runStatus);
        state.put("busy", busy);
        state.put("engineFound", tools != null);
        state.put("signaturesReady", database != null);
        state.put("canUpdate", tools != null && tools.canUpdate());
        state.put("clamdAvailable", tools != null && tools.clamdscan() != null);
        state.put("fangfrisch", fangfrisch != null);
        state.put("rkhunter", rkhunter != null);
        state.put("lynis", lynis != null);
        state.put("yara", YaraRules.present(AppPaths.rulesDir()));
        state.put("yaraText", yaraStatusText());
        state.put("onAccess", OnAccessStatus.describeForCurrentEnvironment());
        state.put("schedule", scheduleMap());
        state.put("wildcardWarnings", ExclusionRules.shellWildcardWarnings(exclusions));
        state.put("autoUpdate", AutoUpdateStore.load());
        state.put("mode", mode);
        state.put("target", target);
        state.put("extraTargets", extraTargets.stream().map(Path::toString).toList());
        state.put("maxFileSizeMb", maxFileSizeMb);
        state.put("action", action);
        state.put("exclusions", exclusions);
        state.put("useClamd", useClamd);
        state.put("log", List.copyOf(logLines));
        state.put("threats", threatMaps());
        state.put("quarantine", quarantineMaps());
        state.put("watching", isWatching());
        state.put("watchStatus", isWatching() ? watchStatusText() : "");
        state.put("home", homeMap());
        state.put("portsStatus", portsStatus.name());
        state.put("portsMessage", portsMessage);
        state.put("ports", portMaps());
        state.put("drives", drives());
        state.put("languages", languageMaps());
        state.put("threatMap", threatMaps.current());
        state.put("abuseCh", abuseChState());
        state.put("engineWizard", engineWizardState());
        return state;
    }

    private Map<String, Object> engineWizardState() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("open", wizardOpen);
        state.put("step", wizardStep);
        state.put("error", wizardError);
        state.put("progress", wizardProgress);
        state.put("latestVersion", latestEngineVersion);
        state.put("systemFound", tools != null && !EngineStore.usingPrivateCopy(tools.clamscan()));
        state.put("privateCopy", tools != null && EngineStore.usingPrivateCopy(tools.clamscan()));
        state.put("installedVersion", EngineStore.installedVersion());
        state.put("updateAvailable", engineUpdateAvailable);
        return state;
    }

    private Map<String, Object> abuseChState() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("keySaved", !new AbuseChKeyStore(AppPaths.abuseChKeyFile()).load().isBlank());
        state.put("keyRejected", abuseChRejected);
        return state;
    }

    private String refreshThreatMap(boolean force) {
        if (threatMapBusy) {
            return ok();
        }
        threatMapBusy = true;
        Thread workerThread = new Thread(() -> {
            try {
                threatMaps.refresh(force);
            } finally {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    threatMapBusy = false;
                    publish();
                });
            }
        }, "threat-map");
        workerThread.setDaemon(true);
        workerThread.start();
        return ok();
    }

    private String setRadarToken(String token) {
        try {
            new RadarTokenStore(AppPaths.radarTokenFile()).save(token);
        } catch (IOException e) {
            ui.alert(Messages.get("settings.radarToken"), Messages.get("settings.radarSaveFailed"));
            return error("token");
        }
        publish();
        return refreshThreatMap(true);
    }

    private String clearRadarToken() {
        try {
            new RadarTokenStore(AppPaths.radarTokenFile()).clear();
        } catch (IOException e) {
            ui.alert(Messages.get("settings.radarToken"), Messages.get("settings.radarSaveFailed"));
            return error("token");
        }
        publish();
        return refreshThreatMap(true);
    }

    private String setAbuseChKey(String key) {
        try {
            new AbuseChKeyStore(AppPaths.abuseChKeyFile()).save(key);
        } catch (IOException e) {
            ui.alert(Messages.get("settings.abuseKey"), Messages.get("settings.abuseSaveFailed"));
            return error("key");
        }
        abuseChRejected = false;
        publish();
        return ok();
    }

    private String clearAbuseChKey() {
        try {
            new AbuseChKeyStore(AppPaths.abuseChKeyFile()).clear();
        } catch (IOException e) {
            ui.alert(Messages.get("settings.abuseKey"), Messages.get("settings.abuseSaveFailed"));
            return error("key");
        }
        abuseChRejected = false;
        publish();
        return ok();
    }

    private String openThreatSource(String source) {
        String url = switch (source) {
            case "mirage" -> "https://mirage.offseq.com/data";
            case "cloudflare" -> "https://radar.cloudflare.com/";
            case "token" -> "https://developers.cloudflare.com/radar/get-started/first-request/";
            case "abusech" -> "https://auth.abuse.ch/";
            default -> "";
        };
        if (url.isBlank()) {
            return error("source");
        }
        try {
            Desktop.getDesktop().browse(URI.create(url));
            return ok();
        } catch (Exception e) {
            return error("source");
        }
    }

    private Map<String, Object> homeMap() {
        Map<String, Object> home = new LinkedHashMap<>();
        home.put("engineFound", tools != null);
        home.put("signatures", signatureText());
        home.put("signaturesMissing", database == null);
        home.put("lastScan", lastScanMap());
        home.put("quarantine", quarantineCount());
        home.put("watch", isWatching());
        FirewallStatus firewallStatus = readFirewallStatus();
        home.put("firewall", firewallStatus.name());
        home.put("firewallText", firewallText(firewallStatus));
        return home;
    }

    private String signatureText() {
        if (database == null) {
            return Messages.get("home.signaturesMissing");
        }
        if (lastSignatureInfo == null) {
            return signatureReadFailed ? Messages.get("engine.signatureReadFailed") : Messages.get("engine.searching");
        }
        String dateText = lastSignatureInfo.formatDailyDate(Messages.language().locale());
        if (lastSignatureInfo.stale(LocalDateTime.now(), 7)) {
            return Messages.format("home.signaturesStale", dateText);
        }
        return Messages.format("home.signatures", dateText);
    }

    private Map<String, Object> lastScanMap() {
        try {
            ScanRecord record = ScanHistory.lastScan();
            if (record == null) {
                return null;
            }
            Map<String, Object> scan = new LinkedHashMap<>();
            scan.put("at", record.startedAt());
            scan.put("targets", record.targets());
            scan.put("threats", record.threats());
            return scan;
        } catch (IOException e) {
            return null;
        }
    }

    private int quarantineCount() {
        try {
            return quarantineStore.list().size();
        } catch (IOException e) {
            return 0;
        }
    }

    private List<Map<String, Object>> threatMaps() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < threatRows.size(); i++) {
            ThreatRow row = threatRows.get(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("index", i);
            item.put("file", row.quarantine() != null ? row.quarantine().original().toString() : row.threat().file().toString());
            item.put("signature", row.threat().signature());
            item.put("context", row.context() == null ? "" : row.context());
            item.put("quarantineId", row.quarantine() == null ? "" : row.quarantine().id());
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> quarantineMaps() {
        List<Map<String, Object>> items = new ArrayList<>();
        try {
            for (QuarantineItem item : quarantineStore.list()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", item.id());
                map.put("original", item.original().toString());
                map.put("stored", item.stored().toString());
                map.put("signature", item.signature());
                items.add(map);
            }
        } catch (IOException ignored) {
            // The section shows an empty list if the index cannot be read.
        }
        return items;
    }

    private List<Map<String, Object>> portMaps() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < portsRules.size(); i++) {
            FirewallRule rule = portsRules.get(i);
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("index", i);
            map.put("name", rule.name());
            map.put("port", rule.portFrom() == rule.portTo() ? Integer.toString(rule.portFrom()) : rule.portFrom() + "-" + rule.portTo());
            map.put("protocol", rule.protocol());
            map.put("action", rule.action());
            map.put("removable", rule.removable());
            items.add(map);
        }
        return items;
    }

    private List<String> drives() {
        List<String> roots = new ArrayList<>();
        File[] listed = File.listRoots();
        if (listed != null) {
            for (File root : listed) {
                roots.add(root.getAbsolutePath());
            }
        }
        return roots;
    }

    private List<Map<String, String>> languageMaps() {
        List<Map<String, String>> items = new ArrayList<>();
        for (AppLanguage language : AppLanguage.values()) {
            items.add(Map.of("tag", language.tag(), "name", language.nativeName()));
        }
        return items;
    }

    private String yaraStatusText() {
        boolean present = YaraRules.present(AppPaths.rulesDir());
        if (clamdScanWouldRun()) {
            return present ? Messages.get("yara.diskUnused") : Messages.get("yara.none");
        }
        return present ? Messages.get("yara.ready") : Messages.get("yara.none");
    }

    private boolean clamdScanWouldRun() {
        return useClamd
                && tools != null
                && tools.clamdscan() != null
                && selectedAction() == ThreatAction.REPORT;
    }

    private String resolvedTheme() {
        AppTheme choice = Theme.choice();
        if (choice == AppTheme.SYSTEM) {
            return Theme.systemPrefersDark() ? "dark" : "light";
        }
        return choice.tag();
    }

    private static FirewallStatus readFirewallStatus() {
        try {
            return FirewallCommands.forCurrentOs().status();
        } catch (Exception e) {
            return FirewallStatus.MISSING;
        }
    }

    private static String firewallText(FirewallStatus status) {
        if (status == FirewallStatus.READY) {
            return Messages.get("home.firewallReady");
        }
        if (status == FirewallStatus.DISABLED) {
            return Messages.get("home.firewallDisabled");
        }
        if (status == FirewallStatus.NEEDS_ADMIN) {
            return Messages.get("home.firewallNeedsAdmin");
        }
        return Messages.get("home.firewallMissing");
    }

    private boolean isWatching() {
        return folderWatch != null;
    }

    private String watchStatusText() {
        return Messages.format("watch.status", watchedDirectory);
    }

    private boolean isManualOrScheduledScan() {
        return "scan".equals(lastRunKind) || "scheduled".equals(lastRunKind) || "watch".equals(lastRunKind);
    }

    private static boolean isDestructive(ThreatAction selected) {
        return selected == ThreatAction.QUARANTINE || selected == ThreatAction.DELETE;
    }

    private void appendLog(String line) {
        logLines.add(line == null ? "" : line);
    }

    private static String ok() {
        return "{\"ok\":true}";
    }

    private static String error(String code) {
        return Json.stringify(Map.of("ok", false, "error", code == null ? "" : code));
    }

    private static String rootMessage(Exception error) {
        Throwable current = error;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? error.toString() : current.getMessage();
    }

    static List<Path> chooseWithDialog(Frame owner, boolean directoriesOnly, boolean multiple) {
        FileDialog dialog = new FileDialog(owner, Messages.get("action.browseEllipsis"), FileDialog.LOAD);
        dialog.setMultipleMode(multiple);
        if (directoriesOnly) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true");
        }
        dialog.setVisible(true);
        if (directoriesOnly) {
            System.setProperty("apple.awt.fileDialogForDirectories", "false");
        }
        File[] files = dialog.getFiles();
        List<Path> paths = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                paths.add(file.toPath());
            }
        }
        return paths;
    }
}
