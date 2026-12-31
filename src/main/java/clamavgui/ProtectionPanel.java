package clamavgui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

final class ProtectionPanel extends JPanel {
    final JLabel onAccessStatus = new JLabel("");
    final JButton watchFolderButton = new JButton(Messages.get("button.watch"));
    final JButton stopWatchButton = new JButton(Messages.get("button.stopWatch"));
    final JButton scheduleButton = new JButton(Messages.get("button.schedule"));
    final JButton rootkitButton = new JButton(Messages.get("button.rootkits"));
    final JButton auditButton = new JButton(Messages.get("button.audit"));

    ProtectionPanel() {
        super(new BorderLayout(0, 12));
        setOpaque(false);
        onAccessStatus.setForeground(Theme.MUTED);
        onAccessStatus.setFont(Theme.uiFont(12f));
        JPanel buttons = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 6));
        buttons.setOpaque(false);
        buttons.add(watchFolderButton);
        buttons.add(stopWatchButton);
        buttons.add(scheduleButton);
        buttons.add(rootkitButton);
        buttons.add(auditButton);
        add(onAccessStatus, BorderLayout.NORTH);
        add(buttons, BorderLayout.CENTER);
        rootkitButton.setVisible(false);
        auditButton.setVisible(false);
        stopWatchButton.setEnabled(false);
    }

    void refreshLanguage() {
        watchFolderButton.setText(Messages.get("button.watch"));
        stopWatchButton.setText(Messages.get("button.stopWatch"));
        scheduleButton.setText(Messages.get("button.schedule"));
        rootkitButton.setText(Messages.get("button.rootkits"));
        auditButton.setText(Messages.get("button.audit"));
    }

    void refreshTheme() {
        onAccessStatus.setForeground(Theme.MUTED);
    }
}
