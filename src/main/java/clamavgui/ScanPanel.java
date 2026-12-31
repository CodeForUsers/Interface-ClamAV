package clamavgui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

final class ScanPanel extends JPanel {
    final JLabel destinationLabel = label(Messages.get("label.destination"));
    final JLabel pathLabel = label(Messages.get("label.path"));
    final JLabel fileLimitLabel = label(Messages.get("label.fileLimit"));
    final JLabel actionLabel = label(Messages.get("label.action"));
    final JLabel exclusionsLabel = label(Messages.get("label.exclusions"));
    final JLabel unitMbLabel = muted(Messages.get("unit.mb"));
    final JLabel exclusionHint = muted(Messages.get("exclusion.hint"));
    final JRadioButton folderMode = new JRadioButton(Messages.get("mode.folder"), true);
    final JRadioButton fileMode = new JRadioButton(Messages.get("mode.file"));
    final JRadioButton driveMode = new JRadioButton(Messages.get("mode.drive"));
    final JTextField targetField = new JTextField();
    final JComboBox<String> driveBox = new JComboBox<>();
    final JButton browseButton = new JButton(Messages.get("action.browse"));
    final JSpinner sizeSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 2048, 1));
    final JLabel defaultLimitHint = muted(Messages.get("hint.defaultLimit"));
    final JLabel sizeLimitNote = muted(Messages.get("hint.sizeLimit"));
    final JComboBox<String> actionBox = new JComboBox<>(new String[] {
            Messages.get("action.report"), Messages.get("action.quarantine"), Messages.get("action.delete")
    });
    final JTextArea exclusionsArea = new JTextArea(4, 40);
    final JLabel exclusionWarning = muted(" ");
    final JCheckBox useClamdBox = new JCheckBox(Messages.get("clamd.use"));
    final JLabel clamdLimitHint = muted(Messages.get("clamd.limitHint"));
    final JButton scanButton = new JButton(Messages.get("scan.start"));
    final JButton stopButton = new JButton(Messages.get("scan.stop"));
    final JLabel runStatus = new JLabel(Messages.get("status.ready"));
    final JProgressBar progress = new JProgressBar();
    final LogView log = new LogView();
    final DefaultTableModel threatModel = new DefaultTableModel(new Object[] {
            Messages.get("table.file"), Messages.get("table.detection"), Messages.get("table.context")
    }, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JTable threatTable = new JTable(threatModel);
    final JButton openFolderButton = new JButton(Messages.get("button.openFolder"));
    final JButton restoreButton = new JButton(Messages.get("button.restore"));
    final JButton deleteQuarantineButton = new JButton(Messages.get("button.deleteQuarantine"));
    final JButton logButton = new JButton(Messages.get("button.log"));
    private final JPanel controlsPanel;
    private final JScrollPane tableScroll;
    private final JScrollPane logScroll;
    private JScrollPane exclusionsScroll;

    ScanPanel() {
        super(new BorderLayout(0, 14));
        setOpaque(false);
        controlsPanel = controls();
        add(controlsPanel, BorderLayout.NORTH);

        threatTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        threatTable.setFillsViewportHeight(true);
        threatTable.getTableHeader().setReorderingAllowed(false);
        tableScroll = new JScrollPane(threatTable);
        tableScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        tableScroll.setPreferredSize(new Dimension(700, 120));

        JPanel threatActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        threatActions.setOpaque(false);
        threatActions.add(openFolderButton);
        threatActions.add(restoreButton);
        threatActions.add(deleteQuarantineButton);

        JPanel threatPanel = new JPanel(new BorderLayout(0, 8));
        threatPanel.setOpaque(false);
        threatPanel.add(tableScroll, BorderLayout.CENTER);
        threatPanel.add(threatActions, BorderLayout.SOUTH);

        logScroll = new JScrollPane(log);
        logScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        logScroll.getViewport().setBackground(Theme.LOG_BG);
        logScroll.setPreferredSize(new Dimension(700, 160));

        JPanel logActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        logActions.setOpaque(false);
        logActions.add(logButton);
        JPanel logPanel = new JPanel(new BorderLayout(0, 8));
        logPanel.setOpaque(false);
        logPanel.add(logScroll, BorderLayout.CENTER);
        logPanel.add(logActions, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, threatPanel, logPanel);
        split.setResizeWeight(0.35);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        ButtonGroup modes = new ButtonGroup();
        modes.add(folderMode);
        modes.add(fileMode);
        modes.add(driveMode);
        scanButton.putClientProperty("JButton.buttonType", "default");
        progress.setVisible(false);
        restoreButton.setVisible(false);
        deleteQuarantineButton.setVisible(false);
        for (File rootDrive : File.listRoots()) {
            driveBox.addItem(rootDrive.getAbsolutePath());
        }
        runStatus.setText(Messages.get("status.ready"));
    }

    void refreshLanguage() {
        destinationLabel.setText(Messages.get("label.destination"));
        pathLabel.setText(Messages.get("label.path"));
        fileLimitLabel.setText(Messages.get("label.fileLimit"));
        actionLabel.setText(Messages.get("label.action"));
        exclusionsLabel.setText(Messages.get("label.exclusions"));
        unitMbLabel.setText(Messages.get("unit.mb"));
        exclusionHint.setText(Messages.get("exclusion.hint"));
        folderMode.setText(Messages.get("mode.folder"));
        fileMode.setText(Messages.get("mode.file"));
        driveMode.setText(Messages.get("mode.drive"));
        browseButton.setText(Messages.get("action.browse"));
        defaultLimitHint.setText(Messages.get("hint.defaultLimit"));
        sizeLimitNote.setText(Messages.get("hint.sizeLimit"));
        useClamdBox.setText(Messages.get("clamd.use"));
        clamdLimitHint.setText(Messages.get("clamd.limitHint"));
        scanButton.setText(Messages.get("scan.start"));
        stopButton.setText(Messages.get("scan.stop"));
        openFolderButton.setText(Messages.get("button.openFolder"));
        restoreButton.setText(Messages.get("button.restore"));
        deleteQuarantineButton.setText(Messages.get("button.deleteQuarantine"));
        logButton.setText(Messages.get("button.log"));
        int actionIndex = actionBox.getSelectedIndex();
        actionBox.removeAllItems();
        actionBox.addItem(Messages.get("action.report"));
        actionBox.addItem(Messages.get("action.quarantine"));
        actionBox.addItem(Messages.get("action.delete"));
        if (actionIndex >= 0) {
            actionBox.setSelectedIndex(actionIndex);
        }
        threatModel.setColumnIdentifiers(new Object[] {
                Messages.get("table.file"), Messages.get("table.detection"), Messages.get("table.context")
        });
        updateExclusionWarning();
        log.refreshPlaceholder();
    }

    void refreshTheme() {
        destinationLabel.setForeground(Theme.INK);
        pathLabel.setForeground(Theme.INK);
        fileLimitLabel.setForeground(Theme.INK);
        actionLabel.setForeground(Theme.INK);
        exclusionsLabel.setForeground(Theme.INK);
        unitMbLabel.setForeground(Theme.MUTED);
        exclusionHint.setForeground(Theme.MUTED);
        defaultLimitHint.setForeground(Theme.MUTED);
        sizeLimitNote.setForeground(Theme.MUTED);
        clamdLimitHint.setForeground(Theme.MUTED);
        exclusionWarning.setForeground(Theme.INK);
        runStatus.setForeground(Theme.MUTED);
        controlsPanel.setBackground(Theme.SURFACE);
        controlsPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)
        ));
        tableScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        logScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        logScroll.getViewport().setBackground(Theme.LOG_BG);
        exclusionsScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        log.refreshTheme();
    }

    void updateLimitHint() {
        int value = (Integer) sizeSpinner.getValue();
        defaultLimitHint.setVisible(value == 0);
    }

    void updateExclusionWarning() {
        List<String> warnings = ExclusionRules.shellWildcardWarnings(exclusionsArea.getText());
        if (warnings.isEmpty()) {
            exclusionWarning.setText(" ");
            return;
        }
        exclusionWarning.setText(Messages.format("exclusion.wildcard", String.join(", ", warnings)));
    }

    private JPanel controls() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Theme.SURFACE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)
        ));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 12);
        panel.add(destinationLabel, c);

        JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        modes.setOpaque(false);
        modes.add(folderMode);
        modes.add(fileMode);
        modes.add(driveMode);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(modes, c);

        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(pathLabel, c);

        JPanel pathRow = new JPanel(new BorderLayout(8, 0));
        pathRow.setOpaque(false);
        targetField.setEditable(false);
        pathRow.add(targetField, BorderLayout.CENTER);
        pathRow.add(driveBox, BorderLayout.WEST);
        pathRow.add(browseButton, BorderLayout.EAST);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(pathRow, c);

        c.gridx = 0;
        c.gridy = 2;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(12, 0, 4, 12);
        panel.add(fileLimitLabel, c);

        JPanel options = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        options.setOpaque(false);
        sizeSpinner.setPreferredSize(new Dimension(72, sizeSpinner.getPreferredSize().height));
        options.add(sizeSpinner);
        options.add(unitMbLabel);
        options.add(defaultLimitHint);
        options.add(sizeLimitNote);
        sizeSpinner.addChangeListener(e -> updateLimitHint());
        updateLimitHint();
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(options, c);

        c.gridx = 0;
        c.gridy = 3;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(4, 0, 12, 12);
        panel.add(actionLabel, c);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(4, 0, 12, 0);
        panel.add(actionBox, c);

        c.gridx = 0;
        c.gridy = 4;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(0, 0, 4, 12);
        c.anchor = GridBagConstraints.NORTHWEST;
        panel.add(exclusionsLabel, c);

        JPanel exclusionsPanel = new JPanel(new BorderLayout(0, 4));
        exclusionsPanel.setOpaque(false);
        exclusionsArea.setLineWrap(false);
        exclusionsArea.setFont(Theme.uiFont(12f));
        exclusionsScroll = new JScrollPane(exclusionsArea);
        exclusionsScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        exclusionsPanel.add(exclusionsScroll, BorderLayout.CENTER);
        JPanel exclusionNotes = new JPanel();
        exclusionNotes.setOpaque(false);
        exclusionNotes.setLayout(new BoxLayout(exclusionNotes, BoxLayout.Y_AXIS));
        exclusionNotes.add(exclusionHint);
        exclusionWarning.setForeground(Theme.INK);
        exclusionNotes.add(exclusionWarning);
        exclusionsPanel.add(exclusionNotes, BorderLayout.SOUTH);
        exclusionsArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateExclusionWarning();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateExclusionWarning();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                updateExclusionWarning();
            }
        });
        updateExclusionWarning();
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.BOTH;
        c.insets = new Insets(0, 0, 12, 0);
        panel.add(exclusionsPanel, c);

        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        useClamdBox.setVisible(false);
        useClamdBox.setOpaque(false);
        clamdLimitHint.setVisible(false);
        buttons.add(useClamdBox);
        buttons.add(scanButton);
        buttons.add(stopButton);
        runStatus.setForeground(Theme.MUTED);
        actions.add(buttons, BorderLayout.WEST);
        actions.add(runStatus, BorderLayout.EAST);

        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 2;
        c.weighty = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 8, 0);
        panel.add(actions, c);

        progress.setStringPainted(false);
        c.gridy = 6;
        c.insets = new Insets(0, 0, 0, 0);
        panel.add(progress, c);

        c.gridy = 7;
        c.insets = new Insets(4, 0, 0, 0);
        panel.add(clamdLimitHint, c);
        return panel;
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(Theme.INK);
        return label;
    }

    private static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(Theme.MUTED);
        label.setFont(Theme.uiFont(12f));
        return label;
    }
}
