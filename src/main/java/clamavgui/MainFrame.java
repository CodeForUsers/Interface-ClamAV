package clamavgui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsConfiguration;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.Image;
import java.awt.AWTException;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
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
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.JComponent;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.text.JTextComponent;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.TransferHandler;
import javax.swing.table.DefaultTableModel;

final class MainFrame extends JFrame {
    private enum Mode { FOLDER, FILE, DRIVE }

    private record ThreatRow(Threat threat, QuarantineItem quarantine) {
    }

    private final JLabel title = new JLabel("ClamAV");
    private final JLabel subtitle = new JLabel(Messages.get("window.subtitle"));
    private final JLabel engineStatus = new JLabel(Messages.get("engine.searching"));
    private final JLabel yaraStatus = new JLabel(Messages.get("yara.none"));
    private JPanel root;
    private JPanel sidebar;
    private final JButton installClamAvButton = new JButton(Messages.get("button.installClamAv"));
    private final HomePanel homePanel = new HomePanel();
    private final ScanPanel scanPanel = new ScanPanel();
    private final QuarantinePanel quarantinePanel = new QuarantinePanel();
    private final PortsPanel portsPanel = new PortsPanel();
    private final ProtectionPanel protectionPanel = new ProtectionPanel();
    private final SettingsPanel settingsPanel = new SettingsPanel();
    private final JLabel onAccessStatus = protectionPanel.onAccessStatus;
    private final JRadioButton folderMode = scanPanel.folderMode;
    private final JRadioButton fileMode = scanPanel.fileMode;
    private final JRadioButton driveMode = scanPanel.driveMode;
    private final JTextField targetField = scanPanel.targetField;
    private final JComboBox<String> driveBox = scanPanel.driveBox;
    private final JButton browseButton = scanPanel.browseButton;
    private final JSpinner sizeSpinner = scanPanel.sizeSpinner;
    private final JComboBox<String> actionBox = scanPanel.actionBox;
    private final JTextArea exclusionsArea = scanPanel.exclusionsArea;
    private final JCheckBox useClamdBox = scanPanel.useClamdBox;
    private final JLabel clamdLimitHint = scanPanel.clamdLimitHint;
    private final JButton scanButton = scanPanel.scanButton;
    private final JButton stopButton = scanPanel.stopButton;
    private final JLabel runStatus = scanPanel.runStatus;
    private final JProgressBar progress = scanPanel.progress;
    private final LogView log = scanPanel.log;
    private final DefaultTableModel threatModel = scanPanel.threatModel;
    private final JTable threatTable = scanPanel.threatTable;
    private final JButton openFolderButton = scanPanel.openFolderButton;
    private final JButton restoreButton = scanPanel.restoreButton;
    private final JButton deleteQuarantineButton = scanPanel.deleteQuarantineButton;
    private final JButton logButton = scanPanel.logButton;
    private final DefaultTableModel quarantineModel = quarantinePanel.quarantineModel;
    private final JTable quarantineTable = quarantinePanel.quarantineTable;
    private final JButton quarantineRestoreButton = quarantinePanel.quarantineRestoreButton;
    private final JButton quarantineDeleteButton = quarantinePanel.quarantineDeleteButton;
    private final JButton quarantineOpenFolderButton = quarantinePanel.quarantineOpenFolderButton;
    private final JButton updateButton = settingsPanel.updateButton;
    private final JButton extraUpdateButton = settingsPanel.extraUpdateButton;
    private final JButton rootkitButton = protectionPanel.rootkitButton;
    private final JButton auditButton = protectionPanel.auditButton;
    private final JButton aboutButton = settingsPanel.aboutButton;
    private final JButton historyButton = settingsPanel.historyButton;
    private final JButton dataButton = settingsPanel.dataButton;
    private final JButton rulesButton = settingsPanel.rulesButton;
    private final JButton scheduleButton = protectionPanel.scheduleButton;
    private final JButton watchFolderButton = protectionPanel.watchFolderButton;
    private final JButton stopWatchButton = protectionPanel.stopWatchButton;
    private final JComboBox<AppLanguage> languageBox = settingsPanel.languageBox;
    private final JComboBox<AppTheme> themeBox = settingsPanel.themeBox;
    private final JCheckBox autoUpdateBox = settingsPanel.autoUpdateBox;
    private final CardLayout workCards = new CardLayout();
    private final JPanel workArea = new JPanel(workCards);
    private final Map<AppSection, JButton> sectionButtons = new EnumMap<>(AppSection.class);
    private final List<QuarantineItem> quarantineItems = new ArrayList<>();
    private AppSection currentSection = AppSection.HOME;
    private boolean refreshingLanguage;
    private boolean refreshingTheme;
    private boolean refreshingAutoUpdate;
    private LocalDate lastStaleNoticeDay;

    private final QuarantineStore quarantineStore = new QuarantineStore(AppPaths.quarantineDir());
    private final ScheduleStore scheduleStore = new ScheduleStore(AppPaths.scheduleFile());
    private final List<String> scanLines = Collections.synchronizedList(new ArrayList<>());
    private final List<ThreatRow> threatRows = new ArrayList<>();
    private final List<Path> extraTargets = new ArrayList<>();
    private boolean chosenPathsActive;
    private boolean confirmationOpen;
    private boolean closeAfterScan;
    private QuarantineRecorder quarantineRecorder;
    private ThreatAction watchConfirmedAction;
    private final Set<Path> watchRescanAfterCurrent = new LinkedHashSet<>();
    private SwingWorker<WatchFileStability.Result, Void> watchWaitWorker;
    private Path watchPreparingTarget;
    private String lastScanResultStatus;
    private Integer lastScanExitCode;
    private boolean lastScanStopped;

    private ClamAvLocator.Tools tools;
    private Path fangfrisch;
    private Path rkhunter;
    private Path lynis;
    private Path database;
    private ProcessSession session;
    private SwingWorker<Integer, String> worker;
    private SwingWorker<String, Void> signatureWorker;
    private SwingWorker<Void, Void> contextWorker;
    private ThreatAction lastAction = ThreatAction.REPORT;
    private Path lastSessionDir;
    private LocalDateTime runStartedAt;
    private String lastRunKind = "scan";
    private String scheduledHistoryTarget;
    private String watchHistoryTarget;
    private String homeHistoryTarget;
    private Path watchScanTarget;
    private Timer scheduleTimer;
    private String lastScheduledRunKey;
    private FolderWatch folderWatch;
    private SignatureInfo lastSignatureInfo;
    private boolean signatureReadFailed;
    private Path watchedDirectory;
    private final Deque<Path> watchQueue = new ArrayDeque<>();

    MainFrame() {
        super("ClamAV");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(860, 700));
        setIconImage(loadIcon());
        build();
        loadPreferences();
        loadAutoUpdatePreference();
        ensureRulesDir();
        refreshEnvironment();
        pack();
        fitToScreen();
        setLocationRelativeTo(null);
        installFileDropHandlers();
        installScheduleTimer();
        installCloseHandlers();
        Runtime.getRuntime().addShutdownHook(new Thread(this::flushQuarantineRecords, "quarantine-shutdown"));
    }

    private void installCloseHandlers() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                requestClose();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                maybeAutoUpdate();
                maybeNotifySignaturesStale();
            }
        });
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                desktop.setQuitHandler((event, response) -> {
                    response.cancelQuit();
                    SwingUtilities.invokeLater(this::requestClose);
                });
            }
        }
    }

    private void requestClose() {
        if (closeAfterScan) {
            return;
        }
        if (needsQuarantineCloseWait()) {
            int answer = showConfirmDialog(
                    Messages.get("close.quarantineRunning"),
                    Messages.get("close.title"),
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
            closeAfterScan = true;
            stopWork();
            waitForScanThenClose();
            return;
        }
        actuallyClose();
    }

    private boolean needsQuarantineCloseWait() {
        return lastAction == ThreatAction.QUARANTINE && worker != null && !worker.isDone();
    }

    private void waitForScanThenClose() {
        if (worker == null || worker.isDone()) {
            flushQuarantineRecords();
            actuallyClose();
            return;
        }
        Timer waiter = new Timer(200, event -> {
            if (worker == null || worker.isDone()) {
                ((Timer) event.getSource()).stop();
                flushQuarantineRecords();
                actuallyClose();
            }
        });
        waiter.start();
    }

    private void actuallyClose() {
        stopFolderWatch();
        if (scheduleTimer != null) {
            scheduleTimer.stop();
        }
        dispose();
        System.exit(0);
    }

    private void flushQuarantineRecords() {
        QuarantineRecorder recorder = quarantineRecorder;
        if (recorder == null) {
            return;
        }
        List<String> snapshot;
        synchronized (scanLines) {
            snapshot = List.copyOf(scanLines);
        }
        recorder.recordOutstandingMoves(snapshot);
    }

    private void fitToScreen() {
        GraphicsConfiguration configuration = getGraphicsConfiguration();
        Rectangle bounds = configuration == null
                ? new Rectangle(Toolkit.getDefaultToolkit().getScreenSize())
                : configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(
                configuration == null ? getGraphicsConfiguration() : configuration);
        int usableWidth = bounds.width - insets.left - insets.right - 24;
        int usableHeight = bounds.height - insets.top - insets.bottom - 24;
        int width = Math.min(Math.max(getWidth(), 860), Math.max(usableWidth, 860));
        int height = Math.min(getHeight(), Math.max(usableHeight, 700));
        if (getWidth() > usableWidth || getHeight() > usableHeight) {
            setSize(Math.min(width, usableWidth), Math.min(height, usableHeight));
        }
        if (getHeight() > usableHeight) {
            setSize(Math.min(getWidth(), usableWidth), usableHeight);
        }
    }

    private void build() {
        root = new JPanel(new BorderLayout(16, 16));
        root.setBackground(Theme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        root.add(header(), BorderLayout.NORTH);
        root.add(sidebar(), BorderLayout.WEST);
        root.add(workArea(), BorderLayout.CENTER);
        setContentPane(root);

        folderMode.addActionListener(e -> applyMode());
        fileMode.addActionListener(e -> applyMode());
        driveMode.addActionListener(e -> applyMode());
        browseButton.addActionListener(e -> browse());
        homePanel.quickButton.addActionListener(e -> startQuickScan());
        homePanel.fullButton.addActionListener(e -> startFullScan());
        homePanel.customButton.addActionListener(e -> showSection(AppSection.SCAN));
        scanButton.addActionListener(e -> startScan());
        stopButton.addActionListener(e -> stopWork());
        updateButton.addActionListener(e -> startUpdate());
        extraUpdateButton.addActionListener(e -> startExtraUpdate());
        rootkitButton.addActionListener(e -> startRootkitCheck());
        auditButton.addActionListener(e -> startAuditCheck());
        logButton.addActionListener(e -> openLog());
        aboutButton.addActionListener(e -> showAbout());
        historyButton.addActionListener(e -> showHistory());
        dataButton.addActionListener(e -> openDataDir());
        rulesButton.addActionListener(e -> openRulesDir());
        scheduleButton.addActionListener(e -> openScheduleDialog());
        watchFolderButton.addActionListener(e -> startFolderWatch());
        stopWatchButton.addActionListener(e -> stopFolderWatch());
        installClamAvButton.addActionListener(e -> openClamAvDownloads());
        installClamAvButton.setVisible(false);
        openFolderButton.addActionListener(e -> openSelectedFolder());
        restoreButton.addActionListener(e -> restoreSelected());
        deleteQuarantineButton.addActionListener(e -> deleteSelectedQuarantine());
        quarantineRestoreButton.addActionListener(e -> restoreSelectedQuarantineItem());
        quarantineDeleteButton.addActionListener(e -> deleteSelectedQuarantineItem());
        quarantineOpenFolderButton.addActionListener(e -> openQuarantineFolder());
        languageBox.addActionListener(e -> applySelectedLanguage());
        themeBox.addActionListener(e -> applySelectedTheme());
        autoUpdateBox.addActionListener(e -> saveAutoUpdatePreference());
        quarantineTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateQuarantineButtons();
            }
        });
        updateQuarantineButtons();
        threatTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateThreatButtons();
            }
        });
        getRootPane().setDefaultButton(scanButton);
        updateThreatButtons();
        useClamdBox.addActionListener(e -> updateClamdHint());
        actionBox.addActionListener(e -> refreshYaraStatus());

        driveBox.addActionListener(e -> {
            if (driveMode.isSelected()) {
                extraTargets.clear();
                chosenPathsActive = false;
                refreshDestinationControls();
                updateTargetStatus();
            }
        });
        applyMode();
        runStatus.setText(Messages.get("status.ready"));
        refreshEnvironment();
    }

    private JPanel header() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);

        JLabel icon = new JLabel(new ImageIcon(loadIcon().getScaledInstance(28, 28, Image.SCALE_SMOOTH)));
        title.setFont(Theme.uiFont(22f).deriveFont(java.awt.Font.BOLD));
        title.setForeground(Theme.INK);
        subtitle.setForeground(Theme.MUTED);
        subtitle.setFont(Theme.uiFont(12.5f));

        JPanel titles = new JPanel(new BorderLayout());
        titles.setOpaque(false);
        titles.add(title, BorderLayout.NORTH);
        titles.add(subtitle, BorderLayout.SOUTH);

        JPanel left = new JPanel(new BorderLayout(10, 0));
        left.setOpaque(false);
        left.add(icon, BorderLayout.WEST);
        left.add(titles, BorderLayout.CENTER);

        engineStatus.setForeground(Theme.MUTED);
        engineStatus.setFont(Theme.uiFont(12f));
        yaraStatus.setForeground(Theme.MUTED);
        yaraStatus.setFont(Theme.uiFont(12f));
        JPanel statusLines = new JPanel();
        statusLines.setOpaque(false);
        statusLines.setLayout(new BoxLayout(statusLines, BoxLayout.Y_AXIS));
        statusLines.add(engineStatus);
        statusLines.add(yaraStatus);
        JPanel enginePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        enginePanel.setOpaque(false);
        enginePanel.add(installClamAvButton);
        enginePanel.add(statusLines);
        header.add(left, BorderLayout.WEST);
        header.add(enginePanel, BorderLayout.EAST);
        return header;
    }

    private JPanel workArea() {
        workArea.setOpaque(false);
        workArea.add(homePanel, AppSection.HOME.id());
        workArea.add(scanPanel, AppSection.SCAN.id());
        workArea.add(quarantinePanel, AppSection.QUARANTINE.id());
        workArea.add(portsPanel, AppSection.PORTS.id());
        workArea.add(protectionPanel, AppSection.PROTECTION.id());
        workArea.add(settingsPanel, AppSection.SETTINGS.id());
        showSection(AppSection.HOME);
        return workArea;
    }

    private JPanel sidebar() {
        sidebar = new JPanel();
        sidebar.setOpaque(true);
        sidebar.setBackground(Theme.SURFACE);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(10, 8, 10, 8)
        ));
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(168, 0));
        for (AppSection section : AppSection.values()) {
            JButton button = sectionButton(section);
            sectionButtons.put(section, button);
            sidebar.add(button);
            sidebar.add(javax.swing.Box.createVerticalStrut(6));
        }
        markActiveSection();
        return sidebar;
    }

    private JButton sectionButton(AppSection section) {
        JButton button = new JButton(Messages.get(section.titleKey()));
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        button.addActionListener(e -> showSection(section));
        return button;
    }

    private void showSection(AppSection section) {
        currentSection = section;
        workCards.show(workArea, section.id());
        markActiveSection();
        if (section == AppSection.HOME) {
            refreshHomeStatus();
        }
        if (section == AppSection.QUARANTINE) {
            refreshQuarantineList();
        }
        if (section == AppSection.PORTS) {
            portsPanel.refresh();
        }
    }

    private void markActiveSection() {
        for (Map.Entry<AppSection, JButton> entry : sectionButtons.entrySet()) {
            boolean active = entry.getKey() == currentSection;
            JButton button = entry.getValue();
            button.setOpaque(true);
            button.setContentAreaFilled(true);
            button.setBackground(active ? Theme.ACCENT : Theme.SURFACE);
            button.setForeground(active ? Theme.ACCENT_TEXT : Theme.INK);
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(active ? Theme.ACCENT : Theme.LINE),
                    BorderFactory.createEmptyBorder(6, 10, 6, 10)
            ));
        }
    }

    private void applyMode() {
        extraTargets.clear();
        chosenPathsActive = false;
        boolean drive = driveMode.isSelected();
        if (!drive) {
            String text = targetField.getText();
            if (text.isBlank() || isPlaceholderTarget(text)) {
                targetField.setText(fileMode.isSelected()
                        ? Messages.get("target.noFile")
                        : Messages.get("target.noFolder"));
            }
        }
        refreshDestinationControls();
        updateTargetStatus();
    }

    private void refreshDestinationControls() {
        boolean drive = driveMode.isSelected();
        boolean driveOnly = drive && !chosenPathsActive;
        driveBox.setVisible(driveOnly);
        targetField.setVisible(!drive || chosenPathsActive);
        browseButton.setVisible(!drive || chosenPathsActive);
        targetField.getParent().revalidate();
        targetField.getParent().repaint();
    }

    private void browse() {
        JFileChooser chooser = new JFileChooser();
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileSelectionMode(fileMode.isSelected()
                ? JFileChooser.FILES_ONLY
                : JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File[] selected = chooser.getSelectedFiles();
            if (selected != null && selected.length > 0) {
                applyDroppedFiles(List.of(selected));
            }
        }
    }

    private void applyDroppedFiles(List<File> files) {
        if (files == null || files.isEmpty() || isRunBusy()) {
            return;
        }
        extraTargets.clear();
        targetField.setText(files.getFirst().getAbsolutePath());
        for (int i = 1; i < files.size(); i++) {
            extraTargets.add(files.get(i).toPath());
        }
        chosenPathsActive = true;
        refreshDestinationControls();
        updateTargetStatus();
    }

    private TransferHandler createFileDropHandler() {
        return new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                if (isRunBusy()) {
                    return false;
                }
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            public boolean importData(TransferSupport support) {
                if (isRunBusy()) {
                    return false;
                }
                try {
                    @SuppressWarnings("unchecked")
                    List<File> files = (List<File>) support.getTransferable()
                            .getTransferData(DataFlavor.javaFileListFlavor);
                    applyDroppedFiles(files);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        };
    }

    private TransferHandler fileDropHandlerForTextComponent(JTextComponent text) {
        TransferHandler fallback = text.getTransferHandler();
        TransferHandler files = createFileDropHandler();
        return new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                if (files.canImport(support)) {
                    return true;
                }
                return fallback != null && fallback.canImport(support);
            }

            @Override
            public boolean importData(TransferSupport support) {
                if (support.isDataFlavorSupported(DataFlavor.javaFileListFlavor) && files.canImport(support)) {
                    return files.importData(support);
                }
                return fallback != null && fallback.importData(support);
            }
        };
    }

    private void installFileDropHandlers() {
        TransferHandler files = createFileDropHandler();
        setTransferHandler(files);
        installFileDropHandlersOnContainer(getContentPane(), files);
    }

    private void installFileDropHandlersOnContainer(Container parent, TransferHandler files) {
        if (parent instanceof JComponent component) {
            if (component instanceof JTextComponent text && component != targetField) {
                component.setTransferHandler(fileDropHandlerForTextComponent(text));
            } else {
                component.setTransferHandler(files);
            }
        }
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) {
                installFileDropHandlersOnContainer(container, files);
            }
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
        installClamAvButton.setVisible(tools == null);
        if (tools == null) {
            lastSignatureInfo = null;
            signatureReadFailed = false;
            engineStatus.setText(Messages.get("engine.missing"));
        } else if (database == null) {
            lastSignatureInfo = null;
            signatureReadFailed = false;
            engineStatus.setText(Messages.get("engine.missingSignatures"));
            maybeAutoUpdate();
        } else {
            refreshSignatureStatus();
        }
        boolean idle = !isRunBusy();
        boolean clamdAvailable = tools != null && tools.clamdscan() != null;
        useClamdBox.setVisible(clamdAvailable);
        if (!clamdAvailable) {
            useClamdBox.setSelected(false);
        }
        updateClamdHint();
        scanButton.setEnabled(idle && tools != null && database != null);
        updateButton.setEnabled(idle && tools != null && tools.canUpdate());
        extraUpdateButton.setVisible(fangfrisch != null);
        extraUpdateButton.setEnabled(idle && fangfrisch != null);
        rootkitButton.setVisible(rkhunter != null);
        rootkitButton.setEnabled(idle && rkhunter != null);
        auditButton.setVisible(lynis != null);
        auditButton.setEnabled(idle && lynis != null);
        useClamdBox.setEnabled(idle && clamdAvailable);
        refreshYaraStatus();
        refreshOnAccessStatus();
        refreshWatchButtons();
        if (isWatching() && idle) {
            restoreWatchStatusIfIdle();
        } else if (idle && isIdleStatusText(runStatus.getText())) {
            if (tools == null) {
                runStatus.setText(Messages.get("status.installClamAv"));
            } else if (database == null) {
                runStatus.setText(Messages.get("status.updateSignatures"));
            } else {
                updateTargetStatus();
            }
        }
        homePanel.setBusy(!idle);
        refreshHomeStatus();
    }

    private void refreshSignatureStatus() {
        ClamAvLocator.Tools currentTools = tools;
        Path currentDatabase = database;
        signatureWorker = new SwingWorker<>() {
            @Override
            protected String doInBackground() throws Exception {
                ProcessSession versionSession = new ProcessSession();
                String[] versionLine = {null};
                versionSession.run(
                        ClamCommands.version(currentTools.clamscan(), currentDatabase),
                        null,
                        line -> {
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
                        engineStatus.setText(Messages.get("engine.signatureReadFailed"));
                        refreshHomeStatus();
                        return;
                    }
                    SignatureInfo info = SignatureInfo.parse(line);
                    lastSignatureInfo = info;
                    signatureReadFailed = false;
                    String dateText = info.formatDailyDate(Messages.language().locale());
                    String status = info.stale(LocalDateTime.now(), 7)
                            ? Messages.format("engine.signaturesStale", dateText)
                            : Messages.format("engine.signatures", info.dailyVersion(), dateText);
                    engineStatus.setText(status);
                    refreshHomeStatus();
                    maybeNotifySignaturesStale();
                    maybeAutoUpdate();
                } catch (Exception e) {
                    lastSignatureInfo = null;
                    signatureReadFailed = true;
                    engineStatus.setText(Messages.get("engine.signatureReadFailed"));
                    refreshHomeStatus();
                }
            }
        };
        signatureWorker.execute();
    }

    private ThreatAction selectedAction() {
        return switch (actionBox.getSelectedIndex()) {
            case 1 -> ThreatAction.QUARANTINE;
            case 2 -> ThreatAction.DELETE;
            default -> ThreatAction.REPORT;
        };
    }

    private void startQuickScan() {
        startHomeScan(ScanPresets.quickTargets(ScanPresets.currentHome()), true);
    }

    private void startFullScan() {
        startHomeScan(ScanPresets.fullTargets(ScanPresets.currentHome()), false);
    }

    private void startHomeScan(List<Path> targets, boolean quick) {
        if (isRunBusy()) {
            return;
        }
        if (tools == null) {
            refreshHomeStatus();
            return;
        }
        if (targets == null || targets.isEmpty()) {
            if (quick) {
                showError(Messages.get("home.quickMissing"));
            }
            return;
        }
        if (database == null) {
            showError(Messages.get("status.updateSignatures"));
            return;
        }
        for (Path target : targets) {
            if (!Files.exists(target)) {
                showError(Messages.format("error.pathMissing", target));
                return;
            }
        }
        lastRunKind = "scan";
        scheduledHistoryTarget = null;
        watchHistoryTarget = null;
        homeHistoryTarget = ScanPresets.historyLabel(targets);
        showSection(AppSection.SCAN);
        runScanOnTargets(targets, ThreatAction.REPORT);
    }

    private void startScan() {
        if (isRunBusy()) {
            return;
        }
        lastRunKind = "scan";
        scheduledHistoryTarget = null;
        watchHistoryTarget = null;
        homeHistoryTarget = null;
        List<Path> targets = scanTargets();
        if (targets.isEmpty()) {
            showError(Messages.get("error.chooseTarget"));
            drainWatchQueueIfIdle();
            return;
        }
        for (Path target : targets) {
            if (!Files.exists(target)) {
                showError(Messages.format("error.pathMissing", target));
                drainWatchQueueIfIdle();
                return;
            }
        }
        ThreatAction action = selectedAction();
        if (!confirmThreatAction(action)) {
            drainWatchQueueIfIdle();
            return;
        }
        if (isRunBusy()) {
            return;
        }
        if (driveMode.isSelected() && !chosenPathsActive) {
            int answer = showConfirmDialog(
                    Messages.get("confirm.driveScan"),
                    Messages.get("confirm.driveScanTitle"),
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.INFORMATION_MESSAGE
            );
            if (answer != JOptionPane.OK_OPTION) {
                drainWatchQueueIfIdle();
                return;
            }
            if (isRunBusy()) {
                return;
            }
        }

        runScanOnTargets(targets, action);
    }

    private void startFolderWatch() {
        if (tools == null) {
            showError(Messages.get("error.installBeforeWatch"));
            return;
        }
        if (database == null) {
            showError(Messages.get("error.updateBeforeWatch"));
            return;
        }
        if (folderWatch != null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return;
        }
        Path directory = selected.toPath();
        if (!Files.isDirectory(directory)) {
            showError(Messages.get("error.notAFolder"));
            return;
        }
        ThreatAction action = selectedAction();
        if (!confirmThreatAction(action)) {
            return;
        }
        if (isRunBusy()) {
            showError(Messages.get("error.waitBeforeWatch"));
            return;
        }
        try {
            Path absolute = directory.toAbsolutePath().normalize();
            folderWatch = FolderWatch.start(absolute, path -> SwingUtilities.invokeLater(() -> onWatchedFile(path)));
            watchedDirectory = absolute;
            watchQueue.clear();
            watchScanTarget = null;
            watchPreparingTarget = null;
            watchRescanAfterCurrent.clear();
            watchConfirmedAction = action;
            lastScanResultStatus = null;
            lastScanExitCode = null;
            lastScanStopped = false;
            clearThreats();
            log.clearForRun();
            runStatus.setText(watchStatusText());
            refreshWatchButtons();
        } catch (IOException e) {
            showError(Messages.format("error.watchFailed", e.getMessage()));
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
        refreshWatchButtons();
        if (!isRunBusy()) {
            updateTargetStatus();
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
        if (isRunBusy()) {
            watchQueue.addLast(absolute);
            return;
        }
        if (WatchPathCoalescing.prefersQueuedPathsBeforeNewWatchScan(watchQueue, false)) {
            watchQueue.addLast(absolute);
            processWatchQueue();
            return;
        }
        startWatchScan(absolute);
    }

    private void drainWatchQueueIfIdle() {
        if (isWatching() && !isRunBusy()) {
            processWatchQueue();
        }
    }

    private void processWatchQueue() {
        if (folderWatch == null || isRunBusy()) {
            restoreWatchStatusIfIdle();
            return;
        }
        while (!watchQueue.isEmpty() && !isRunBusy()) {
            Path next = watchQueue.pollFirst();
            if (next == null) {
                break;
            }
            next = next.toAbsolutePath().normalize();
            if (WatchPathCoalescing.isQueued(next, watchQueue)
                    || WatchPathCoalescing.isCurrentlyScanning(next, watchScanTarget)
                    || WatchPathCoalescing.isCurrentlyScanning(next, watchPreparingTarget)) {
                continue;
            }
            if (!Files.isRegularFile(next)) {
                continue;
            }
            startWatchScan(next);
            return;
        }
        restoreWatchStatusIfIdle();
    }

    private void startWatchScan(Path target) {
        if (tools == null || database == null || folderWatch == null) {
            return;
        }
        if (!Files.exists(target)) {
            processWatchQueue();
            return;
        }
        Path absolute = target.toAbsolutePath().normalize();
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
                WatchFileStability.Result result;
                try {
                    result = get();
                } catch (Exception e) {
                    log.appendLine(Messages.format("log.watchWriteCheckFailed", absolute));
                    processWatchQueue();
                    return;
                }
                if (result.disappeared()) {
                    processWatchQueue();
                    return;
                }
                if (!result.stable()) {
                    log.appendLine(Messages.format("log.fileStillChanging", absolute));
                }
                if (isRunBusy()) {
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

    private void beginWatchScan(Path target) {
        ThreatAction action = selectedAction();
        if (isDestructive(action) && action != watchConfirmedAction) {
            if (!confirmThreatAction(action)) {
                processWatchQueue();
                return;
            }
            watchConfirmedAction = action;
            if (isRunBusy()) {
                if (!WatchPathCoalescing.isQueued(target, watchQueue)) {
                    watchQueue.addLast(target);
                }
                return;
            }
        }
        lastRunKind = "watch";
        scheduledHistoryTarget = null;
        watchHistoryTarget = target.toAbsolutePath().normalize().toString();
        homeHistoryTarget = null;
        runScanOnTargets(List.of(target), action);
    }

    private static boolean isDestructive(ThreatAction action) {
        return action == ThreatAction.QUARANTINE || action == ThreatAction.DELETE;
    }

    private boolean confirmThreatAction(ThreatAction action) {
        if (action == ThreatAction.QUARANTINE) {
            int answer = showConfirmDialog(
                    Messages.get("confirm.quarantine"),
                    Messages.get("action.quarantine"),
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );
            return answer == JOptionPane.OK_OPTION;
        }
        if (action == ThreatAction.DELETE) {
            int answer = showConfirmDialog(
                    Messages.get("confirm.delete"),
                    Messages.get("confirm.deleteTitle"),
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );
            return answer == JOptionPane.OK_OPTION;
        }
        return true;
    }

    private int showConfirmDialog(String message, String title, int optionType, int messageType) {
        confirmationOpen = true;
        try {
            return JOptionPane.showConfirmDialog(this, message, title, optionType, messageType);
        } finally {
            confirmationOpen = false;
        }
    }

    private void runScanOnTargets(List<Path> targets, ThreatAction action) {
        Path sessionDir = null;
        if (action == ThreatAction.QUARANTINE) {
            try {
                sessionDir = quarantineStore.sessionDir();
            } catch (IOException e) {
                showError(Messages.format("error.quarantineDir", e.getMessage()));
                processWatchQueue();
                return;
            }
        }

        ExclusionRules exclusionRules;
        try {
            exclusionRules = ExclusionRules.parseLines(exclusionsArea.getText());
        } catch (IllegalArgumentException e) {
            showError(Messages.get("error.invalidExclusion"));
            processWatchQueue();
            return;
        }

        int maxMb = (Integer) sizeSpinner.getValue();
        Path clamscan = tools.clamscan();
        Path db = database;
        lastAction = action;
        lastSessionDir = sessionDir;
        boolean watchScan = "watch".equals(lastRunKind) && isWatching();
        if (!watchScan) {
            clearThreats();
            lastScanResultStatus = null;
            lastScanExitCode = null;
            lastScanStopped = false;
        }
        quarantineRecorder = action == ThreatAction.QUARANTINE ? new QuarantineRecorder(quarantineStore) : null;
        ScanRequest request = new ScanRequest(
                targets,
                db,
                maxMb,
                action,
                sessionDir,
                exclusionRules.files(),
                exclusionRules.dirs(),
                AppPaths.rulesDir(),
                AppPaths.unofficialDir());
        boolean preferClamd = useClamdBox.isSelected();
        List<String> command = ClamCommands.windowScan(clamscan, tools.clamdscan(), preferClamd, request);
        Path commandDir = ClamCommands.windowScanWorkingDir(
                clamscan, tools.clamdscan(), preferClamd, request);
        if ("watch".equals(lastRunKind) && targets.size() == 1) {
            watchScanTarget = targets.getFirst().toAbsolutePath().normalize();
        }
        if (watchScan) {
            log.appendLine("");
            log.appendLine(Messages.format("log.watchPrefix", targets.getFirst()));
        }
        runCommand(
                Messages.get("status.scanning"),
                command,
                commandDir,
                this::finishScan,
                !watchScan
        );
    }

    private boolean isWatching() {
        return folderWatch != null;
    }

    private String watchStatusText() {
        return Messages.format("watch.status", watchedDirectory);
    }

    private void restoreWatchStatusIfIdle() {
        if (isWatching() && !isRunBusy()) {
            if (shouldKeepScanResultVisible()) {
                runStatus.setText(lastScanResultStatus + " · " + watchStatusText());
            } else {
                runStatus.setText(watchStatusText());
            }
        }
    }

    private boolean shouldKeepScanResultVisible() {
        return lastScanResultStatus != null
                && !lastScanResultStatus.isBlank()
                && !Messages.get("watch.watching").equals(lastScanResultStatus)
                && !lastScanResultStatus.startsWith(Messages.get("watch.watching") + " ");
    }

    private void refreshWatchButtons() {
        boolean watching = isWatching();
        boolean canWatch = tools != null && database != null;
        watchFolderButton.setEnabled(!watching && canWatch);
        stopWatchButton.setEnabled(watching);
    }

    private void installScheduleTimer() {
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
    }

    private void checkScheduledScan() {
        ScanSchedule schedule;
        try {
            schedule = scheduleStore.loadFromFile();
        } catch (IOException e) {
            return;
        }
        if (!schedule.enabled()) {
            return;
        }
        if (isRunBusy()) {
            return;
        }
        if (confirmationOpen) {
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
        Path target = Path.of(schedule.target());
        if (!Files.exists(target)) {
            return;
        }
        if (tools == null || database == null) {
            return;
        }
        lastScheduledRunKey = runKey;
        startScheduledScan(target);
    }

    private boolean claimScheduledRun() {
        ScheduledRunClaim.Result result = ScheduledRunClaim.claim(AppPaths.dataDir(), LocalDate.now());
        if (result == ScheduledRunClaim.Result.CLAIMED) {
            return true;
        }
        if (result == ScheduledRunClaim.Result.ALREADY) {
            log.appendLine(Messages.get("log.scheduledAlreadyRan"));
            return false;
        }
        log.appendLine(Messages.get("log.scheduledClaimFailed"));
        return false;
    }

    private void startScheduledScan(Path target) {
        lastRunKind = "scheduled";
        scheduledHistoryTarget = target.toString();
        homeHistoryTarget = null;
        ExclusionRules exclusionRules;
        try {
            exclusionRules = ExclusionRules.parseLines(exclusionsArea.getText());
        } catch (IllegalArgumentException e) {
            log.appendLine(Messages.get("log.scheduledSkipped"));
            drainWatchQueueIfIdle();
            return;
        }
        if (!claimScheduledRun()) {
            drainWatchQueueIfIdle();
            return;
        }
        int maxMb = (Integer) sizeSpinner.getValue();
        Path clamscan = tools.clamscan();
        Path db = database;
        lastAction = ThreatAction.REPORT;
        lastSessionDir = null;
        clearThreats();
        ScanRequest request = new ScanRequest(
                List.of(target),
                db,
                maxMb,
                ThreatAction.REPORT,
                null,
                exclusionRules.files(),
                exclusionRules.dirs(),
                AppPaths.rulesDir(),
                AppPaths.unofficialDir());
        runCommand(
                Messages.get("status.scheduled"),
                ClamCommands.scan(clamscan, request),
                clamscan.getParent(),
                this::finishScan
        );
    }

    private void openScheduleDialog() {
        ScanSchedule current;
        try {
            current = scheduleStore.loadFromFile();
        } catch (IOException e) {
            current = new ScanSchedule(false, "", "09:00");
        }
        JCheckBox enabledBox = new JCheckBox(Messages.get("schedule.daily"), current.enabled());
        JTextField scheduleTargetField = new JTextField(current.target(), 32);
        JTextField timeField = new JTextField(current.dailyTime(), 6);
        JButton pickTarget = new JButton(Messages.get("action.browseEllipsis"));
        pickTarget.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File selected = chooser.getSelectedFile();
                if (selected != null) {
                    scheduleTargetField.setText(selected.getAbsolutePath());
                }
            }
        });
        JPanel fields = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 0, 4, 8);
        fields.add(label(Messages.get("label.destination")), c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        JPanel targetRow = new JPanel(new BorderLayout(8, 0));
        targetRow.setOpaque(false);
        targetRow.add(scheduleTargetField, BorderLayout.CENTER);
        targetRow.add(pickTarget, BorderLayout.EAST);
        fields.add(targetRow, c);
        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        fields.add(label(Messages.get("label.time")), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        fields.add(timeField, c);
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        fields.add(enabledBox, c);
        int answer = JOptionPane.showConfirmDialog(
                this,
                fields,
                Messages.get("schedule.title"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        ScanSchedule saved = new ScanSchedule(
                enabledBox.isSelected(),
                scheduleTargetField.getText().trim(),
                timeField.getText().trim());
        try {
            scheduleStore.save(saved);
        } catch (IllegalArgumentException e) {
            showError(Messages.get("error.invalidTime"));
            return;
        }
        syncOsSchedule(saved);
    }

    private void syncOsSchedule(ScanSchedule schedule) {
        try {
            new OsScheduleTask().sync(schedule);
        } catch (OsScheduleTask.JarMissingException e) {
            showError(Messages.get("schedule.jarMissing"));
        } catch (IOException e) {
            showError(Messages.get(schedule.enabled()
                    ? "schedule.taskFailed"
                    : "schedule.taskRemoveFailed"));
        }
    }

    private void startUpdate() {
        lastRunKind = "update";
        try {
            Path config = DatabaseSetup.ensureConfig();
            Path freshclam = tools.freshclam();
            runCommand(
                    Messages.get("status.updating"),
                    ClamCommands.update(freshclam, config),
                    freshclam.getParent(),
                    code -> finishUpdate(code)
            );
        } catch (IOException e) {
            showError(Messages.format("error.signatureConfig", e.getMessage()));
        }
    }

    private void startRootkitCheck() {
        if (rkhunter == null) {
            return;
        }
        lastRunKind = "hostcheck";
        runCommand(
                Messages.get("status.rootkits"),
                HostChecks.command("rkhunter", rkhunter),
                rkhunter.getParent(),
                this::finishHostCheck);
    }

    private void startAuditCheck() {
        if (lynis == null) {
            return;
        }
        lastRunKind = "hostcheck";
        runCommand(
                Messages.get("status.auditing"),
                HostChecks.command("lynis", lynis),
                lynis.getParent(),
                this::finishHostCheck);
    }

    private void startExtraUpdate() {
        lastRunKind = "update";
        if (fangfrisch == null) {
            return;
        }
        try {
            Path config = FangfrischSetup.ensureConfig();
            Path metadataDb = AppPaths.dataDir().resolve("fangfrisch.sqlite");
            java.util.List<java.util.List<String>> steps =
                    ClamCommands.fangfrischUpdateSteps(fangfrisch, config, metadataDb);
            runFangfrischUpdateSteps(steps, 0, fangfrisch.getParent());
        } catch (IOException e) {
            showError(Messages.format("error.fangfrischConfig", e.getMessage()));
        }
    }

    private void runFangfrischUpdateSteps(
            java.util.List<java.util.List<String>> steps, int index, Path workDir) {
        if (index >= steps.size()) {
            finishUpdate(0);
            return;
        }
        java.util.List<String> command = steps.get(index);
        boolean lastStep = index == steps.size() - 1;
        String status = index == 0 && steps.size() > 1
                ? Messages.get("status.fangfrischInit")
                : Messages.get("status.extraUpdating");
        runCommand(
                status,
                command,
                workDir,
                code -> {
                    if (code == 0 && !lastStep) {
                        runFangfrischUpdateSteps(steps, index + 1, workDir);
                    } else {
                        finishUpdate(code);
                    }
                },
                index == 0
        );
    }

    private void runCommand(String status, java.util.List<String> command, Path workDir, java.util.function.IntConsumer onDone) {
        runCommand(status, command, workDir, onDone, true);
    }

    private void runCommand(
            String status,
            java.util.List<String> command,
            Path workDir,
            java.util.function.IntConsumer onDone,
            boolean clearLog) {
        runStartedAt = LocalDateTime.now();
        scanLines.clear();
        if (clearLog) {
            log.clearForRun();
        } else if (!"watch".equals(lastRunKind)) {
            log.appendLine("");
        }
        log.appendLine(String.join(" ", command));
        setBusy(true);
        runStatus.setText(status);
        progress.setVisible(true);
        progress.setIndeterminate(true);
        session = new ProcessSession();
        worker = new SwingWorker<>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return session.run(command, workDir, line -> publish(line));
            }

            @Override
            protected void process(java.util.List<String> chunks) {
                for (String line : chunks) {
                    log.appendLine(line);
                    scanLines.add(line);
                    recordQuarantineLine(line);
                }
            }

            @Override
            protected void done() {
                progress.setIndeterminate(false);
                progress.setVisible(false);
                setBusy(false);
                int exitCode;
                try {
                    exitCode = get();
                    onDone.accept(exitCode);
                } catch (Exception e) {
                    exitCode = -1;
                    runStatus.setText(Messages.get("status.error"));
                    log.appendLine(Messages.format("log.operationFailed", rootMessage(e)));
                    log.appendLine(Messages.format("cli.exitCode", exitCode));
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
                    maybeNotifyScanFinished();
                    if (threats > 0) {
                        maybeNotify(
                                Messages.get("notify.threatFound"),
                                runStatus.getText(),
                                TrayIcon.MessageType.WARNING);
                    }
                    if (isWatching()) {
                        restoreWatchStatusIfIdle();
                    }
                }
                if ("update".equals(lastRunKind) && exitCode != 0
                        && (session == null || !session.wasCancelled())) {
                    maybeNotify(
                            Messages.get("notify.updateFailed"),
                            runStatus.getText(),
                            TrayIcon.MessageType.ERROR);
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
        fillThreatTable();
        if (session != null && session.wasCancelled()) {
            lastScanStopped = true;
            lastScanExitCode = null;
            lastScanResultStatus = Messages.get("status.stopped");
            runStatus.setText(isWatching() ? lastScanResultStatus + " · " + watchStatusText() : Messages.get("status.stopped"));
            progress.setValue(0);
            log.appendLine(Messages.get("log.scanStopped"));
            return;
        }
        List<String> snapshot;
        synchronized (scanLines) {
            snapshot = List.copyOf(scanLines);
        }
        String status = ScanSummary.finishedStatus(exitCode, snapshot);
        lastScanStopped = false;
        lastScanExitCode = exitCode;
        lastScanResultStatus = status;
        runStatus.setText(status);
        progress.setValue(exitCode == 0 || exitCode == 1 ? 100 : 0);
        if (ScanSummary.noFilesScanned(snapshot) && exitCode == 0) {
            log.appendLine(Messages.get("scan.noFilesLog"));
        }
        log.appendLine(Messages.format("cli.exitCode", exitCode));
    }

    private void recordQuarantineLine(String line) {
        if (quarantineRecorder == null) {
            return;
        }
        int before = quarantineRecorder.failures().size();
        quarantineRecorder.accept(line);
        List<String> failures = quarantineRecorder.failures();
        for (int i = before; i < failures.size(); i++) {
            log.appendLine(failures.get(i));
        }
    }

    private void fillThreatTable() {
        boolean accumulate = isWatching() && "watch".equals(lastRunKind);
        if (!accumulate) {
            clearThreats();
        }
        List<String> snapshot;
        synchronized (scanLines) {
            snapshot = List.copyOf(scanLines);
        }
        for (Threat threat : ThreatParser.parseAll(snapshot)) {
            QuarantineItem item = null;
            if (lastAction == ThreatAction.QUARANTINE && quarantineRecorder != null) {
                item = quarantineRecorder.itemFor(threat).orElse(null);
                if (item == null) {
                    log.appendLine(Messages.format("log.clamAvDidNotMove", threat.file()));
                }
            }
            threatRows.add(new ThreatRow(threat, item));
            String fileLabel = item != null ? item.original().toString() : threat.file().toString();
            threatModel.addRow(new Object[] {fileLabel, threat.signature(), ""});
        }
        updateThreatButtons();
        fillThreatContext();
        refreshQuarantineList();
    }

    private void fillThreatContext() {
        if (contextWorker != null && !contextWorker.isDone()) {
            contextWorker.cancel(true);
        }
        if (threatRows.isEmpty()) {
            return;
        }
        List<ThreatRow> snapshot = List.copyOf(threatRows);
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            private final HashLookup hashLookup = new HashLookup();

            @Override
            protected Void doInBackground() {
                for (ThreatRow threatRow : snapshot) {
                    if (isCancelled()) {
                        return null;
                    }
                    String context = contextFor(threatRow, hashLookup);
                    SwingUtilities.invokeLater(() -> applyThreatContext(this, threatRow, context));
                }
                return null;
            }
        };
        contextWorker = worker;
        worker.execute();
    }

    private void applyThreatContext(SwingWorker<?, ?> worker, ThreatRow rowIdentity, String context) {
        if (!ThreatContextApply.shouldApplyContext(worker, contextWorker)) {
            return;
        }
        int index = ThreatContextApply.rowIndexForIdentity(threatRows, rowIdentity);
        if (index < 0 || index >= threatModel.getRowCount()) {
            return;
        }
        threatModel.setValueAt(context, index, 2);
    }

    private static String contextFor(ThreatRow row, HashLookup hashLookup) {
        Path file = row.quarantine() != null ? row.quarantine().stored() : row.threat().file();
        if (!Files.exists(file)) {
            return Messages.get("context.noMatch");
        }
        try {
            String sha256 = FileHash.sha256(file);
            return hashLookup.lookup(sha256)
                    .map(known -> Messages.format("context.known", known.fileName()))
                    .orElse(Messages.get("context.noMatch"));
        } catch (Exception e) {
            return Messages.get("context.noMatch");
        }
    }

    private void clearThreats() {
        if (contextWorker != null && !contextWorker.isDone()) {
            contextWorker.cancel(true);
        }
        threatRows.clear();
        threatModel.setRowCount(0);
        updateThreatButtons();
    }

    private ThreatRow selectedThreat() {
        int row = threatTable.getSelectedRow();
        if (row < 0 || row >= threatRows.size()) {
            return null;
        }
        return threatRows.get(row);
    }

    private void updateThreatButtons() {
        boolean idle = worker == null || worker.isDone();
        ThreatRow selected = idle ? selectedThreat() : null;
        openFolderButton.setEnabled(selected != null);
        boolean quarantine = selected != null && selected.quarantine() != null;
        restoreButton.setVisible(quarantine);
        deleteQuarantineButton.setVisible(quarantine);
        restoreButton.setEnabled(quarantine);
        deleteQuarantineButton.setEnabled(quarantine);
    }

    private void openSelectedFolder() {
        ThreatRow selected = selectedThreat();
        if (selected == null) {
            return;
        }
        Path folder;
        if (selected.quarantine() != null) {
            folder = selected.quarantine().stored().getParent();
            if (folder == null) {
                folder = AppPaths.quarantineDir();
            }
        } else {
            folder = selected.threat().file().getParent();
        }
        if (folder == null) {
            showError(Messages.get("error.openFolder"));
            return;
        }
        try {
            if (!Desktop.isDesktopSupported()) {
                showError(Messages.get("error.cannotOpenFolder"));
                return;
            }
            Desktop.getDesktop().open(folder.toFile());
        } catch (IOException e) {
            showError(Messages.get("error.openFolder"));
        }
    }

    private void restoreSelected() {
        ThreatRow selected = selectedThreat();
        if (selected == null || selected.quarantine() == null) {
            return;
        }
        try {
            quarantineStore.restore(selected.quarantine());
            removeSelectedThreat();
            refreshQuarantineList();
        } catch (IOException e) {
            showError(Messages.format("error.restoreFailed", e.getMessage()));
        }
    }

    private void deleteSelectedQuarantine() {
        ThreatRow selected = selectedThreat();
        if (selected == null || selected.quarantine() == null) {
            return;
        }
        int answer = showConfirmDialog(
                Messages.get("confirm.deleteQuarantine"),
                Messages.get("button.deleteQuarantine"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE
        );
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            quarantineStore.delete(selected.quarantine());
            removeSelectedThreat();
            refreshQuarantineList();
        } catch (IOException e) {
            showError(Messages.format("error.deleteQuarantine", e.getMessage()));
        }
    }

    private void removeSelectedThreat() {
        int row = threatTable.getSelectedRow();
        if (row < 0 || row >= threatRows.size()) {
            return;
        }
        threatRows.remove(row);
        threatModel.removeRow(row);
        updateThreatButtons();
    }

    private void finishHostCheck(int exitCode) {
        if (session != null && session.wasCancelled()) {
            runStatus.setText(Messages.get("status.stopped"));
            progress.setValue(0);
            log.appendLine(Messages.get("log.checkStopped"));
            return;
        }
        if (exitCode == 0) {
            runStatus.setText(Messages.get("status.checkDone"));
            progress.setValue(100);
        } else {
            runStatus.setText(Messages.get("status.checkWarnings"));
            progress.setValue(0);
        }
        log.appendLine(Messages.format("cli.exitCode", exitCode));
    }

    private void finishUpdate(int exitCode) {
        if (session != null && session.wasCancelled()) {
            runStatus.setText(Messages.get("status.stopped"));
            progress.setValue(0);
            log.appendLine(Messages.get("log.updateStopped"));
            return;
        }
        database = SignatureStore.findDatabase(AppPaths.databaseDir()).orElse(null);
        if (exitCode == 0) {
            runStatus.setText(database == null
                    ? Messages.get("status.updateNoNew")
                    : Messages.get("status.signaturesUpdated"));
            progress.setValue(100);
        } else {
            runStatus.setText(Messages.get("status.updateFailed"));
            progress.setValue(0);
        }
        log.appendLine(Messages.format("cli.exitCode", exitCode));
    }

    private void loadAutoUpdatePreference() {
        refreshingAutoUpdate = true;
        try {
            autoUpdateBox.setSelected(new AutoUpdateStore(AppPaths.autoUpdateFile()).loadFromFile());
        } catch (IOException e) {
            autoUpdateBox.setSelected(true);
        } finally {
            refreshingAutoUpdate = false;
        }
    }

    private void saveAutoUpdatePreference() {
        if (refreshingAutoUpdate) {
            return;
        }
        try {
            new AutoUpdateStore(AppPaths.autoUpdateFile()).save(autoUpdateBox.isSelected());
        } catch (IllegalStateException e) {
            showError(Messages.get("settings.autoUpdateSaveFailed"));
            loadAutoUpdatePreference();
        }
    }

    private void maybeAutoUpdate() {
        if (!isShowing()) {
            return;
        }
        if (tools == null || !tools.canUpdate()) {
            return;
        }
        if (signatureWorker != null && !signatureWorker.isDone() && database != null) {
            return;
        }
        boolean automaticOn = AutoUpdateStore.load();
        boolean missing = database == null;
        LocalDate lastAttempt = AutoUpdateAttempt.load(AppPaths.autoUpdateAttemptFile());
        if (!AutoUpdateDecision.shouldStart(
                automaticOn,
                tools.canUpdate(),
                isRunBusy(),
                missing,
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
        if (isFocused() || !SystemTray.isSupported()) {
            return;
        }
        lastStaleNoticeDay = today;
        maybeNotify(
                Messages.get("notify.signaturesStale"),
                engineStatus.getText(),
                TrayIcon.MessageType.WARNING);
    }

    private void stopWork() {
        if (session != null) {
            session.cancel();
        }
        if (worker != null && !worker.isDone()) {
            runStatus.setText(Messages.get("status.stopping"));
        }
    }

    private void openLog() {
        Path file = AppPaths.logFile();
        if (!Files.exists(file)) {
            showError(Messages.get("error.noLog"));
            return;
        }
        try {
            if (!Desktop.isDesktopSupported()) {
                showError(Messages.get("error.cannotOpenLog"));
                return;
            }
            Desktop.getDesktop().open(file.toFile());
        } catch (IOException e) {
            showError(Messages.get("error.openLog"));
        }
    }

    private void showAbout() {
        String engine = tools == null ? Messages.get("engine.notFound") : tools.clamscan().toString();
        JOptionPane.showMessageDialog(
                this,
                Messages.format("about.body", engine),
                Messages.get("button.about"),
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    private Path pathFromTargetField() {
        String text = targetField.getText();
        if (text == null || text.isBlank() || isPlaceholderTarget(text)) {
            return null;
        }
        return Path.of(text);
    }

    private Path selectedTarget() {
        if (driveMode.isSelected() && !chosenPathsActive) {
            Object selected = driveBox.getSelectedItem();
            return selected == null ? null : Path.of(selected.toString());
        }
        return pathFromTargetField();
    }

    private List<Path> scanTargets() {
        if (!extraTargets.isEmpty()) {
            Path first = pathFromTargetField();
            if (first == null) {
                return List.of();
            }
            List<Path> targets = new ArrayList<>();
            targets.add(first);
            targets.addAll(extraTargets);
            return targets;
        }
        Path single = selectedTarget();
        return single == null ? List.of() : List.of(single);
    }

    private int targetCount() {
        return scanTargets().size();
    }

    private void updateTargetStatus() {
        if (!isIdleForTargetStatus()) {
            return;
        }
        if (isWatching()) {
            restoreWatchStatusIfIdle();
            return;
        }
        int count = targetCount();
        if (count > 1) {
            runStatus.setText(Messages.format("status.targets", count));
            return;
        }
        if (tools == null) {
            runStatus.setText(Messages.get("status.installClamAv"));
        } else if (database == null) {
            runStatus.setText(Messages.get("status.updateSignatures"));
        } else {
            runStatus.setText(Messages.get("status.ready"));
        }
    }

    private boolean isIdleForTargetStatus() {
        return !isRunBusy();
    }

    private boolean isRunBusy() {
        if (confirmationOpen) {
            return true;
        }
        if (worker != null && !worker.isDone()) {
            return true;
        }
        return watchWaitWorker != null && !watchWaitWorker.isDone();
    }

    private boolean isManualOrScheduledScan() {
        return "scan".equals(lastRunKind)
                || "scheduled".equals(lastRunKind)
                || "watch".equals(lastRunKind);
    }

    private void setBusy(boolean busy) {
        scanButton.setEnabled(!busy && tools != null && database != null);
        updateButton.setEnabled(!busy && tools != null && tools.canUpdate());
        extraUpdateButton.setEnabled(!busy && fangfrisch != null);
        rootkitButton.setEnabled(!busy && rkhunter != null);
        auditButton.setEnabled(!busy && lynis != null);
        stopButton.setEnabled(busy);
        refreshWatchButtons();
        browseButton.setEnabled(!busy);
        folderMode.setEnabled(!busy);
        fileMode.setEnabled(!busy);
        driveMode.setEnabled(!busy);
        driveBox.setEnabled(!busy);
        sizeSpinner.setEnabled(!busy);
        actionBox.setEnabled(!busy);
        exclusionsArea.setEnabled(!busy);
        useClamdBox.setEnabled(!busy && tools != null && tools.clamdscan() != null);
        threatTable.setEnabled(!busy);
        updateThreatButtons();
        homePanel.setBusy(busy);
    }

    private void loadPreferences() {
        try {
            applyPreferences(PreferencesStore.load());
        } catch (IOException e) {
            // Keep built-in defaults when the file is missing or unreadable.
        }
    }

    private void applyPreferences(Preferences prefs) {
        switch (prefs.mode()) {
            case "file" -> fileMode.setSelected(true);
            case "drive" -> driveMode.setSelected(true);
            default -> folderMode.setSelected(true);
        }
        applyMode();
        if (prefs.target() != null && !prefs.target().isBlank()) {
            if (driveMode.isSelected()) {
                if (!selectDriveIfPresent(prefs.target())) {
                    targetField.setText(prefs.target());
                    chosenPathsActive = true;
                    refreshDestinationControls();
                }
            } else {
                targetField.setText(prefs.target());
            }
        }
        sizeSpinner.setValue(prefs.maxFileSizeMb());
        int actionIndex = switch (prefs.action()) {
            case "QUARANTINE" -> 1;
            case "DELETE" -> 2;
            default -> 0;
        };
        actionBox.setSelectedIndex(actionIndex);
        exclusionsArea.setText(prefs.exclusions() == null ? "" : prefs.exclusions());
        updateTargetStatus();
    }

    private Preferences currentPreferences() {
        String mode = fileMode.isSelected() ? "file" : driveMode.isSelected() ? "drive" : "folder";
        String driveSelection = null;
        Object selectedDrive = driveBox.getSelectedItem();
        if (selectedDrive != null) {
            driveSelection = selectedDrive.toString();
        }
        String target = PreferenceTargets.forSave(mode, targetField.getText(), driveSelection, chosenPathsActive);
        return new Preferences(
                mode,
                target,
                (Integer) sizeSpinner.getValue(),
                switch (selectedAction()) {
                    case QUARANTINE -> "QUARANTINE";
                    case DELETE -> "DELETE";
                    default -> "REPORT";
                },
                exclusionsArea.getText());
    }

    private String visibleTargetsLabel() {
        String text;
        if (driveMode.isSelected() && !chosenPathsActive) {
            Object selected = driveBox.getSelectedItem();
            text = selected == null ? "" : selected.toString();
        } else {
            text = targetField.getText();
        }
        if (!extraTargets.isEmpty()) {
            return Messages.format("target.extra", text, extraTargets.size());
        }
        return text;
    }

    private boolean selectDriveIfPresent(String drivePath) {
        for (int i = 0; i < driveBox.getItemCount(); i++) {
            Object item = driveBox.getItemAt(i);
            if (item != null && drivePath.equals(item.toString())) {
                driveBox.setSelectedIndex(i);
                return true;
            }
        }
        return false;
    }

    private void recordRunCompletion(int exitCode, int threats) {
        try {
            PreferencesStore.save(currentPreferences());
            String logFile = ScanLog.writeHistory(log.transcript());
            String targets = "update".equals(lastRunKind)
                    ? Messages.get("history.signatureUpdate")
                    : "scheduled".equals(lastRunKind) && scheduledHistoryTarget != null
                            ? scheduledHistoryTarget
                            : "watch".equals(lastRunKind) && watchHistoryTarget != null
                                    ? watchHistoryTarget
                                    : "scan".equals(lastRunKind) && homeHistoryTarget != null
                                            ? homeHistoryTarget
                                            : visibleTargetsLabel();
            String startedAt = runStartedAt == null
                    ? LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    : runStartedAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            ScanHistory.append(new ScanRecord(startedAt, targets, exitCode, threats, logFile, lastRunKind));
        } catch (IOException e) {
            log.appendLine(Messages.format("log.historySaveFailed", e.getMessage()));
        }
    }

    private void maybeNotifyScanFinished() {
        maybeNotify(
                Messages.get("notify.scanFinished"),
                runStatus.getText(),
                TrayIcon.MessageType.INFO);
    }

    private void maybeNotify(String title, String body, TrayIcon.MessageType type) {
        if (isFocused() || !SystemTray.isSupported()) {
            return;
        }
        try {
            SystemTray tray = SystemTray.getSystemTray();
            TrayIcon trayIcon = new TrayIcon(loadIcon(), "ClamAV");
            trayIcon.setImageAutoSize(true);
            tray.add(trayIcon);
            trayIcon.displayMessage(title, body, type);
            Timer remover = new Timer(5000, event -> {
                tray.remove(trayIcon);
                ((Timer) event.getSource()).stop();
            });
            remover.setRepeats(false);
            trayIcon.addActionListener(event -> {
                remover.stop();
                tray.remove(trayIcon);
            });
            remover.start();
        } catch (AWTException | SecurityException ignored) {
            // The status label remains the only notice when the tray is unavailable.
        }
    }

    private void showHistory() {
        try {
            List<ScanRecord> records = ScanHistory.list();
            if (records.isEmpty()) {
                showError(Messages.get("error.noHistory"));
                return;
            }
            String[] labels = records.stream()
                    .map(r -> Messages.format("history.entry", r.startedAt(), r.targets(), r.threats()))
                    .toArray(String[]::new);
            String chosen = (String) JOptionPane.showInputDialog(
                    this,
                    Messages.get("history.prompt"),
                    Messages.get("button.history"),
                    JOptionPane.PLAIN_MESSAGE,
                    null,
                    labels,
                    labels[0]);
            if (chosen == null) {
                return;
            }
            int index = java.util.Arrays.asList(labels).indexOf(chosen);
            if (index < 0 || index >= records.size()) {
                return;
            }
            Path logPath = AppPaths.dataDir().resolve(records.get(index).logFile());
            if (!Files.exists(logPath)) {
                showError(Messages.get("error.historyLogMissing"));
                return;
            }
            loadHistoryLog(Files.readString(logPath));
        } catch (IOException e) {
            showError(Messages.get("error.historyRead"));
        }
    }

    private void loadHistoryLog(String contents) {
        log.clearForRun();
        for (String line : contents.split("\n", -1)) {
            log.appendLine(line);
        }
    }

    private void ensureRulesDir() {
        try {
            Files.createDirectories(AppPaths.rulesDir());
        } catch (IOException ignored) {
        }
    }

    private void refreshYaraStatus() {
        boolean present = YaraRules.present(AppPaths.rulesDir());
        if (clamdScanWouldRun()) {
            yaraStatus.setText(present
                    ? Messages.get("yara.diskUnused")
                    : Messages.get("yara.none"));
            return;
        }
        yaraStatus.setText(present ? Messages.get("yara.ready") : Messages.get("yara.none"));
    }

    private boolean clamdScanWouldRun() {
        return useClamdBox.isSelected()
                && tools != null
                && tools.clamdscan() != null
                && selectedAction() == ThreatAction.REPORT;
    }

    private void updateClamdHint() {
        boolean show = useClamdBox.isVisible() && useClamdBox.isSelected();
        clamdLimitHint.setVisible(show);
        refreshYaraStatus();
    }

    private void refreshOnAccessStatus() {
        onAccessStatus.setText(OnAccessStatus.describeForCurrentEnvironment());
    }

    private void refreshHomeStatus() {
        homePanel.showStatus(new HomeStatus(
                tools != null,
                homeSignatures(),
                lastScanSummary(),
                quarantineCount(),
                isWatching(),
                readFirewallStatus()));
        homePanel.setBusy(isRunBusy());
    }

    private HomeStatus.Signatures homeSignatures() {
        if (database == null) {
            return HomeStatus.Signatures.missing();
        }
        if (lastSignatureInfo == null) {
            return signatureReadFailed
                    ? HomeStatus.Signatures.unknown()
                    : HomeStatus.Signatures.current(Messages.get("engine.searching"));
        }
        String dateText = lastSignatureInfo.formatDailyDate(Messages.language().locale());
        if (lastSignatureInfo.stale(LocalDateTime.now(), 7)) {
            return HomeStatus.Signatures.stale(dateText);
        }
        return HomeStatus.Signatures.current(dateText);
    }

    private String lastScanSummary() {
        try {
            ScanRecord record = ScanHistory.lastScan();
            if (record == null) {
                return null;
            }
            return Messages.format("history.entry", record.startedAt(), record.targets(), record.threats());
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

    private static FirewallStatus readFirewallStatus() {
        try {
            return FirewallCommands.forCurrentOs().status();
        } catch (Exception e) {
            return FirewallStatus.MISSING;
        }
    }

    private void openRulesDir() {
        try {
            Path dir = AppPaths.rulesDir();
            Files.createDirectories(dir);
            refreshYaraStatus();
            if (!Desktop.isDesktopSupported()) {
                showError(Messages.get("error.cannotOpenRules"));
                return;
            }
            Desktop.getDesktop().open(dir.toFile());
        } catch (IOException e) {
            showError(Messages.get("error.openRules"));
        }
    }

    private void openDataDir() {
        try {
            Path dir = AppPaths.dataDir();
            Files.createDirectories(dir);
            if (!Desktop.isDesktopSupported()) {
                showError(Messages.get("error.cannotOpenData"));
                return;
            }
            Desktop.getDesktop().open(dir.toFile());
        } catch (IOException e) {
            showError(Messages.get("error.openData"));
        }
    }

    private void refreshQuarantineList() {
        quarantineItems.clear();
        quarantineModel.setRowCount(0);
        try {
            quarantineItems.addAll(quarantineStore.list());
        } catch (IOException e) {
            showError(Messages.get("error.readQuarantine"));
            updateQuarantineButtons();
            return;
        }
        for (QuarantineItem item : quarantineItems) {
            quarantineModel.addRow(new Object[] {
                    item.original().toString(),
                    item.stored().toString(),
                    item.signature()
            });
        }
        if (!quarantineItems.isEmpty()) {
            quarantineTable.getSelectionModel().setSelectionInterval(0, 0);
        }
        updateQuarantineButtons();
    }

    private void updateQuarantineButtons() {
        boolean selected = quarantineTable.getSelectedRow() >= 0
                && quarantineTable.getSelectedRow() < quarantineItems.size();
        quarantineRestoreButton.setEnabled(selected);
        quarantineDeleteButton.setEnabled(selected);
    }

    private void restoreSelectedQuarantineItem() {
        int row = quarantineTable.getSelectedRow();
        if (row < 0 || row >= quarantineItems.size()) {
            return;
        }
        QuarantineItem item = quarantineItems.get(row);
        try {
            quarantineStore.restore(item);
            removeThreatRowFor(item);
            refreshQuarantineList();
        } catch (IOException e) {
            showError(Messages.format("error.restoreFailed", e.getMessage()));
        }
    }

    private void deleteSelectedQuarantineItem() {
        int row = quarantineTable.getSelectedRow();
        if (row < 0 || row >= quarantineItems.size()) {
            return;
        }
        int answer = showConfirmDialog(
                Messages.get("confirm.deleteQuarantine"),
                Messages.get("button.deleteQuarantine"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        QuarantineItem item = quarantineItems.get(row);
        try {
            quarantineStore.delete(item);
            removeThreatRowFor(item);
            refreshQuarantineList();
        } catch (IOException e) {
            showError(Messages.format("error.deleteQuarantine", e.getMessage()));
        }
    }

    private void applySelectedLanguage() {
        if (refreshingLanguage) {
            return;
        }
        Object selected = languageBox.getSelectedItem();
        if (!(selected instanceof AppLanguage language) || language == Messages.language()) {
            return;
        }
        boolean placeholderTarget = isPlaceholderTarget(targetField.getText());
        AppLanguage installed = Messages.language();
        try {
            new LanguageStore(AppPaths.languageFile()).save(language);
        } catch (IllegalStateException e) {
            showError(Messages.get("language.saveFailed"));
            refreshingLanguage = true;
            languageBox.setSelectedItem(installed);
            refreshingLanguage = false;
            return;
        }
        try {
            Messages.install(language);
        } catch (IOException | IllegalStateException e) {
            showError(Messages.get("language.loadFailed"));
            refreshingLanguage = true;
            languageBox.setSelectedItem(installed);
            refreshingLanguage = false;
            return;
        }
        refreshVisibleText(placeholderTarget);
    }

    private void applySelectedTheme() {
        if (refreshingTheme) {
            return;
        }
        Object selected = themeBox.getSelectedItem();
        if (!(selected instanceof AppTheme theme) || theme == Theme.choice()) {
            return;
        }
        AppTheme installed = Theme.choice();
        try {
            new ThemeStore(AppPaths.themeFile()).save(theme);
        } catch (IllegalStateException e) {
            showError(Messages.get("theme.saveFailed"));
            refreshingTheme = true;
            themeBox.setSelectedItem(installed);
            refreshingTheme = false;
            return;
        }
        Theme.use(theme);
        try {
            Theme.install();
        } catch (IllegalStateException e) {
            Theme.use(installed);
            Theme.install();
            showError(Messages.get("theme.failed"));
            refreshingTheme = true;
            themeBox.setSelectedItem(installed);
            refreshingTheme = false;
            return;
        }
        for (Window window : Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(window);
        }
        refreshTheme();
    }

    private void refreshTheme() {
        root.setBackground(Theme.BACKGROUND);
        title.setForeground(Theme.INK);
        subtitle.setForeground(Theme.MUTED);
        engineStatus.setForeground(Theme.MUTED);
        yaraStatus.setForeground(Theme.MUTED);
        sidebar.setBackground(Theme.SURFACE);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(10, 8, 10, 8)
        ));
        homePanel.refreshTheme();
        scanPanel.refreshTheme();
        quarantinePanel.refreshTheme();
        portsPanel.refreshTheme();
        protectionPanel.refreshTheme();
        settingsPanel.refreshTheme();
        markActiveSection();
        revalidate();
        repaint();
    }

    private void refreshVisibleText(boolean placeholderTarget) {
        subtitle.setText(Messages.get("window.subtitle"));
        homePanel.refreshLanguage();
        scanPanel.refreshLanguage();
        quarantinePanel.refreshLanguage();
        portsPanel.refreshLanguage();
        protectionPanel.refreshLanguage();
        settingsPanel.refreshLanguage();
        installClamAvButton.setText(Messages.get("button.installClamAv"));
        for (Map.Entry<AppSection, JButton> entry : sectionButtons.entrySet()) {
            entry.getValue().setText(Messages.get(entry.getKey().titleKey()));
        }
        if (placeholderTarget) {
            targetField.setText(fileMode.isSelected()
                    ? Messages.get("target.noFile")
                    : Messages.get("target.noFolder"));
        }
        if (!threatRows.isEmpty()) {
            fillThreatContext();
        }
        refreshEnvironment();
        refreshHomeStatus();
        if (!isRunBusy()) {
            refreshFinishedScanStatus();
            if (lastScanResultStatus == null) {
                if (isWatching()) {
                    restoreWatchStatusIfIdle();
                } else {
                    updateTargetStatus();
                }
            } else if (isWatching()) {
                restoreWatchStatusIfIdle();
            } else {
                runStatus.setText(lastScanResultStatus);
            }
        }
        markActiveSection();
    }

    private void refreshFinishedScanStatus() {
        if (lastScanResultStatus == null) {
            return;
        }
        if (lastScanStopped) {
            lastScanResultStatus = Messages.get("status.stopped");
            return;
        }
        if (lastScanExitCode == null) {
            return;
        }
        List<String> snapshot;
        synchronized (scanLines) {
            snapshot = List.copyOf(scanLines);
        }
        lastScanResultStatus = ScanSummary.finishedStatus(lastScanExitCode, snapshot);
    }

    private void removeThreatRowFor(QuarantineItem item) {
        for (int i = 0; i < threatRows.size(); i++) {
            QuarantineItem current = threatRows.get(i).quarantine();
            if (current != null && current.id().equals(item.id())) {
                threatRows.remove(i);
                threatModel.removeRow(i);
                updateThreatButtons();
                return;
            }
        }
    }

    private void openQuarantineFolder() {
        try {
            Path dir = AppPaths.quarantineDir();
            Files.createDirectories(dir);
            if (!Desktop.isDesktopSupported()) {
                showError(Messages.get("error.cannotOpenQuarantine"));
                return;
            }
            Desktop.getDesktop().open(dir.toFile());
        } catch (IOException e) {
            showError(Messages.get("error.openQuarantine"));
        }
    }

    private void openClamAvDownloads() {
        try {
            if (!Desktop.isDesktopSupported()
                    || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                showError(Messages.get("error.openBrowser"));
                return;
            }
            Desktop.getDesktop().browse(URI.create("https://www.clamav.net/downloads"));
        } catch (IOException e) {
            showError(Messages.get("error.openDownloads"));
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "ClamAV", JOptionPane.ERROR_MESSAGE);
    }

    private static boolean isPlaceholderTarget(String text) {
        return text.equals(Messages.get("target.noFile")) || text.equals(Messages.get("target.noFolder"));
    }

    private static boolean isIdleStatusText(String text) {
        return text.equals(Messages.get("status.ready"))
                || text.equals(Messages.get("status.installClamAv"))
                || text.equals(Messages.get("status.updateSignatures"))
                || text.equals(Messages.get("engine.searching"));
    }

    private static String rootMessage(Exception error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(Theme.INK);
        return label;
    }

    private static Image loadIcon() {
        var url = MainFrame.class.getResource("/img/clamav.png");
        if (url == null) {
            return new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        }
        return new ImageIcon(url).getImage();
    }
}
