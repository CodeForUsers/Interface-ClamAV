package clamavgui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

final class PortsPanel extends JPanel {
    @FunctionalInterface
    interface Confirmer {
        boolean confirm(Component parent, String title, String message);
    }

    @FunctionalInterface
    interface FormPrompt {
        FormValues prompt(Component parent);
    }

    record FormValues(String name, String portFrom, String portTo, String protocol, String action) {
    }

    private final FirewallBackend backend;
    private final Confirmer confirmer;
    private final FormPrompt formPrompt;
    private final JLabel statusLabel = new JLabel(" ");
    private final JScrollPane scroll;
    private final DefaultTableModel tableModel = new DefaultTableModel(columnNames(), 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private final JButton addButton = new JButton(Messages.get("ports.add"));
    private final JButton removeButton = new JButton(Messages.get("ports.remove"));
    private final JButton retryButton = new JButton(Messages.get("ports.retryAdmin"));
    private final List<FirewallRule> rows = new ArrayList<>();
    private FirewallStatus currentStatus = FirewallStatus.MISSING;
    private String lastConfirmation = "";
    private String lastMessageKey = "";
    private String lastSystemText = "";

    PortsPanel() {
        this(FirewallCommands.forCurrentOs(), PortsPanel::confirmDialog, PortsPanel::promptForm);
    }

    PortsPanel(FirewallBackend backend) {
        this(backend, PortsPanel::confirmDialog, PortsPanel::promptForm);
    }

    PortsPanel(FirewallBackend backend, Confirmer confirmer, FormPrompt formPrompt) {
        super(new BorderLayout(0, 8));
        this.backend = backend;
        this.confirmer = confirmer;
        this.formPrompt = formPrompt;
        setOpaque(false);
        statusLabel.setForeground(Theme.INK);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateButtons();
            }
        });
        scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(addButton);
        buttons.add(removeButton);
        buttons.add(retryButton);
        add(statusLabel, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        addButton.addActionListener(e -> addFromForm());
        removeButton.addActionListener(e -> removeSelected());
        retryButton.addActionListener(e -> retryWithAdministrator());
        retryButton.setVisible(false);
        removeButton.setEnabled(false);
        addButton.setEnabled(false);
    }

    void refresh() {
        try {
            currentStatus = backend.status();
        } catch (PrivilegeRunner.CancelledException ex) {
            showCancelledRead();
            return;
        } catch (IOException | RuntimeException ex) {
            currentStatus = FirewallStatus.MISSING;
            showStatus(FirewallStatus.MISSING, "");
            clearRows();
            return;
        }
        if (currentStatus == FirewallStatus.DISABLED
                || currentStatus == FirewallStatus.MISSING
                || currentStatus == FirewallStatus.NEEDS_ADMIN) {
            showStatus(currentStatus, "");
            clearRows();
            return;
        }
        try {
            List<FirewallRule> listed = backend.listInbound();
            replaceRows(listed);
            lastMessageKey = "";
            lastSystemText = "";
            showStatus(FirewallStatus.READY, "");
        } catch (IOException ex) {
            if (ex instanceof PrivilegeRunner.CancelledException) {
                showCancelledRead();
                return;
            }
            lastMessageKey = "ports.commandFailed";
            lastSystemText = systemText(ex);
            showMessage(Messages.format("ports.commandFailed", lastSystemText));
            if (rows.isEmpty()) {
                clearRows();
            }
        }
        updateButtons();
    }

    void refreshLanguage() {
        addButton.setText(Messages.get("ports.add"));
        removeButton.setText(Messages.get("ports.remove"));
        retryButton.setText(Messages.get("ports.retryAdmin"));
        tableModel.setColumnIdentifiers(columnNames());
        refillVisibleRows();
        if (!lastMessageKey.isBlank()) {
            showMessage(translatedMessage());
            return;
        }
        showStatus(currentStatus, "");
    }

    void refreshTheme() {
        statusLabel.setForeground(Theme.INK);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
    }

    String statusText() {
        return statusLabel.getText() == null ? "" : statusLabel.getText().trim();
    }

    int rowCount() {
        return tableModel.getRowCount();
    }

    boolean removeEnabled() {
        return removeButton.isEnabled();
    }

    boolean retryVisible() {
        return retryButton.isVisible();
    }

    String lastConfirmation() {
        return lastConfirmation;
    }

    List<FirewallRule> listedRules() {
        return List.copyOf(rows);
    }

    void selectRow(int index) {
        if (index >= 0 && index < tableModel.getRowCount()) {
            table.setRowSelectionInterval(index, index);
        } else {
            table.clearSelection();
        }
        updateButtons();
    }

    void attemptAdd(String name, String portFrom, String portTo, String protocol, String action) {
        List<FirewallRule> parsed;
        try {
            parsed = PortRuleForm.parse(name, portFrom, portTo, protocol, action);
        } catch (IllegalArgumentException ex) {
            lastMessageKey = ex.getMessage();
            lastSystemText = "";
            showMessage(Messages.get(ex.getMessage()));
            return;
        }
        String confirmation = confirmationForAdd(parsed);
        lastConfirmation = confirmation;
        if (!confirmer.confirm(this, Messages.get("ports.confirmAddTitle"), confirmation)) {
            return;
        }
        writeRules(parsed, true);
    }

    void attemptRemove() {
        FirewallRule selected = selectedRule();
        if (selected == null || !selected.removable()) {
            return;
        }
        String confirmation = confirmationForRemove(selected);
        lastConfirmation = confirmation;
        if (!confirmer.confirm(this, Messages.get("ports.confirmRemoveTitle"), confirmation)) {
            return;
        }
        writeRules(List.of(selected), false);
    }

    void retryWithAdministrator() {
        FirewallCommands.retryReadsWithAdministrator(backend);
        refresh();
    }

    static String confirmationForAdd(List<FirewallRule> rules) {
        if (rules.size() == 2) {
            FirewallRule first = rules.get(0);
            return Messages.format(
                    "ports.confirmAddBoth",
                    first.name(),
                    portText(first),
                    actionText(first.action()));
        }
        FirewallRule rule = rules.get(0);
        return Messages.format(
                "ports.confirmAdd",
                rule.name(),
                portText(rule),
                rule.protocol(),
                actionText(rule.action()));
    }

    static String confirmationForRemove(FirewallRule rule) {
        return Messages.format(
                "ports.confirmRemove",
                rule.name(),
                portText(rule),
                rule.protocol(),
                actionText(rule.action()));
    }

    private void addFromForm() {
        FormValues values = formPrompt.prompt(this);
        if (values == null) {
            return;
        }
        attemptAdd(values.name(), values.portFrom(), values.portTo(), values.protocol(), values.action());
    }

    private void removeSelected() {
        attemptRemove();
    }

    private void writeRules(List<FirewallRule> rules, boolean add) {
        int written = 0;
        try {
            for (FirewallRule rule : rules) {
                if (add) {
                    backend.add(rule);
                } else {
                    backend.remove(rule);
                }
                written++;
            }
            refresh();
        } catch (PrivilegeRunner.CancelledException ex) {
            reloadRowsKeepingMessage();
            lastMessageKey = "ports.adminCancelled";
            lastSystemText = "";
            showMessage(Messages.get("ports.adminCancelled"));
        } catch (IOException ex) {
            reloadRowsKeepingMessage();
            lastMessageKey = "ports.commandFailed";
            lastSystemText = systemText(ex);
            showMessage(Messages.format("ports.commandFailed", lastSystemText));
        }
        updateButtons();
    }

    private void reloadRowsKeepingMessage() {
        try {
            if (currentStatus == FirewallStatus.READY) {
                replaceRows(backend.listInbound());
            }
        } catch (IOException ignored) {
            // Keep the write error on screen if the follow-up read fails.
        }
    }

    private void replaceRows(List<FirewallRule> listed) {
        rows.clear();
        if (listed != null) {
            rows.addAll(listed);
        }
        refillVisibleRows();
    }

    private void clearRows() {
        rows.clear();
        tableModel.setRowCount(0);
        table.clearSelection();
        updateButtons();
    }

    private void refillVisibleRows() {
        tableModel.setRowCount(0);
        for (FirewallRule rule : rows) {
            tableModel.addRow(new Object[] {
                    rule.name(),
                    portText(rule),
                    rule.protocol(),
                    actionText(rule.action())
            });
        }
    }

    private void showCancelledRead() {
        currentStatus = FirewallStatus.NEEDS_ADMIN;
        lastMessageKey = "ports.adminCancelled";
        lastSystemText = "";
        showMessage(Messages.get("ports.adminCancelled"));
        retryButton.setVisible(true);
        addButton.setEnabled(false);
        removeButton.setEnabled(false);
    }

    private void showStatus(FirewallStatus status, String extra) {
        currentStatus = status;
        retryButton.setVisible(status == FirewallStatus.NEEDS_ADMIN);
        addButton.setEnabled(status == FirewallStatus.READY);
        lastMessageKey = "";
        lastSystemText = "";
        if (status == FirewallStatus.DISABLED) {
            statusLabel.setText(Messages.get("ports.disabled"));
        } else if (status == FirewallStatus.MISSING) {
            statusLabel.setText(Messages.get("ports.missing"));
        } else if (status == FirewallStatus.NEEDS_ADMIN) {
            statusLabel.setText(Messages.get("ports.needsAdmin"));
        } else if (extra == null || extra.isBlank()) {
            statusLabel.setText(" ");
        } else {
            statusLabel.setText(extra);
        }
        updateButtons();
    }

    private void showMessage(String message) {
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
    }

    private String translatedMessage() {
        if ("ports.commandFailed".equals(lastMessageKey)) {
            return Messages.format("ports.commandFailed", lastSystemText);
        }
        return Messages.get(lastMessageKey);
    }

    private void updateButtons() {
        addButton.setEnabled(currentStatus == FirewallStatus.READY);
        FirewallRule selected = selectedRule();
        removeButton.setEnabled(currentStatus == FirewallStatus.READY
                && selected != null
                && selected.removable());
        retryButton.setVisible(currentStatus == FirewallStatus.NEEDS_ADMIN);
    }

    private FirewallRule selectedRule() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= rows.size()) {
            return null;
        }
        return rows.get(row);
    }

    private static Object[] columnNames() {
        return new Object[] {
                Messages.get("ports.column.name"),
                Messages.get("ports.column.port"),
                Messages.get("ports.column.protocol"),
                Messages.get("ports.column.action")
        };
    }

    private static String portText(FirewallRule rule) {
        if (rule.portFrom() == rule.portTo()) {
            return Integer.toString(rule.portFrom());
        }
        return rule.portFrom() + "-" + rule.portTo();
    }

    private static String actionText(String action) {
        if ("BLOCK".equals(action)) {
            return Messages.get("ports.block");
        }
        return Messages.get("ports.allow");
    }

    private static String systemText(IOException ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? ex.toString() : message;
    }

    private static boolean confirmDialog(Component parent, String title, String message) {
        int answer = JOptionPane.showConfirmDialog(
                parent,
                message,
                title,
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE);
        return answer == JOptionPane.OK_OPTION;
    }

    private static FormValues promptForm(Component parent) {
        JTextField nameField = new JTextField(18);
        JTextField fromField = new JTextField(6);
        JTextField toField = new JTextField(6);
        JComboBox<String> protocolBox = new JComboBox<>(new String[] {
                Messages.get("ports.protocol.tcp"),
                Messages.get("ports.protocol.udp"),
                Messages.get("ports.protocol.both")
        });
        JComboBox<String> actionBox = new JComboBox<>(new String[] {
                Messages.get("ports.allow"),
                Messages.get("ports.block")
        });
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        addFormRow(form, c, 0, Messages.get("ports.form.name"), nameField);
        addFormRow(form, c, 1, Messages.get("ports.form.portFrom"), fromField);
        addFormRow(form, c, 2, Messages.get("ports.form.portTo"), toField);
        addFormRow(form, c, 3, Messages.get("ports.form.protocol"), protocolBox);
        addFormRow(form, c, 4, Messages.get("ports.form.action"), actionBox);
        int answer = JOptionPane.showConfirmDialog(
                parent,
                form,
                Messages.get("ports.form.title"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return null;
        }
        String protocol = protocolToken(protocolBox.getSelectedIndex());
        String action = actionBox.getSelectedIndex() == 1 ? "BLOCK" : "ALLOW";
        String portTo = toField.getText();
        if (portTo == null || portTo.isBlank()) {
            portTo = fromField.getText();
        }
        return new FormValues(nameField.getText(), fromField.getText(), portTo, protocol, action);
    }

    private static void addFormRow(JPanel form, GridBagConstraints c, int row, String label, Component field) {
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, c);
        c.fill = GridBagConstraints.NONE;
    }

    private static String protocolToken(int index) {
        if (index == 1) {
            return "UDP";
        }
        if (index == 2) {
            return "BOTH";
        }
        return "TCP";
    }
}
