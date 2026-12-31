package clamavgui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

record HomeStatus(
        boolean engineFound,
        Signatures signatures,
        String lastScan,
        int quarantineCount,
        boolean watchActive,
        FirewallStatus firewall) {

    record Signatures(Kind kind, String date) {
        enum Kind { MISSING, STALE, CURRENT, UNKNOWN }

        static Signatures missing() {
            return new Signatures(Kind.MISSING, "");
        }

        static Signatures stale(String date) {
            return new Signatures(Kind.STALE, date == null ? "" : date);
        }

        static Signatures current(String date) {
            return new Signatures(Kind.CURRENT, date == null ? "" : date);
        }

        static Signatures unknown() {
            return new Signatures(Kind.UNKNOWN, "");
        }
    }

    static HomeStatus missingEngine() {
        return new HomeStatus(false, Signatures.missing(), null, 0, false, FirewallStatus.MISSING);
    }
}

final class HomePanel extends JPanel {
    final JButton quickButton = new JButton(Messages.get("home.quick"));
    final JButton fullButton = new JButton(Messages.get("home.full"));
    final JButton customButton = new JButton(Messages.get("home.custom"));
    private final JLabel engineLabel = new JLabel(Messages.get("home.engineMissing"));
    private final JLabel signaturesLabel = new JLabel(" ");
    private final JLabel lastScanLabel = new JLabel(Messages.get("home.lastScanNone"));
    private final JLabel quarantineLabel = new JLabel(Messages.format("home.quarantine", 0));
    private final JLabel watchLabel = new JLabel(Messages.get("home.watchOff"));
    private final JLabel firewallLabel = new JLabel(Messages.get("home.firewallMissing"));
    private final JPanel statusCard;
    private HomeStatus lastStatus = HomeStatus.missingEngine();
    private boolean busy;

    HomePanel() {
        super(new BorderLayout(0, 14));
        setOpaque(false);
        statusCard = statusCard();
        add(statusCard, BorderLayout.NORTH);
        add(actions(), BorderLayout.CENTER);
        showStatus(lastStatus);
    }

    void showStatus(HomeStatus status) {
        lastStatus = status == null ? HomeStatus.missingEngine() : status;
        engineLabel.setText(lastStatus.engineFound()
                ? Messages.get("home.engineFound")
                : Messages.get("home.engineMissing"));
        signaturesLabel.setText(signatureText(lastStatus.signatures()));
        if (lastStatus.lastScan() == null || lastStatus.lastScan().isBlank()) {
            lastScanLabel.setText(Messages.get("home.lastScanNone"));
        } else {
            lastScanLabel.setText(Messages.format("home.lastScan", lastStatus.lastScan()));
        }
        quarantineLabel.setText(Messages.format("home.quarantine", lastStatus.quarantineCount()));
        watchLabel.setText(lastStatus.watchActive()
                ? Messages.get("home.watchOn")
                : Messages.get("home.watchOff"));
        firewallLabel.setText(firewallText(lastStatus.firewall()));
        updateScanButtons();
    }

    void setBusy(boolean busy) {
        this.busy = busy;
        updateScanButtons();
    }

    void refreshLanguage() {
        quickButton.setText(Messages.get("home.quick"));
        fullButton.setText(Messages.get("home.full"));
        customButton.setText(Messages.get("home.custom"));
        showStatus(lastStatus);
    }

    void refreshTheme() {
        engineLabel.setForeground(Theme.INK);
        signaturesLabel.setForeground(Theme.INK);
        lastScanLabel.setForeground(Theme.INK);
        quarantineLabel.setForeground(Theme.INK);
        watchLabel.setForeground(Theme.INK);
        firewallLabel.setForeground(Theme.INK);
        statusCard.setBackground(Theme.SURFACE);
        statusCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)
        ));
    }

    String engineText() {
        return engineLabel.getText();
    }

    String firewallText() {
        return firewallLabel.getText();
    }

    String quickText() {
        return quickButton.getText();
    }

    boolean quickEnabled() {
        return quickButton.isEnabled();
    }

    boolean fullEnabled() {
        return fullButton.isEnabled();
    }

    boolean customEnabled() {
        return customButton.isEnabled();
    }

    private void updateScanButtons() {
        boolean signaturesReady = lastStatus.signatures() != null
                && lastStatus.signatures().kind() != HomeStatus.Signatures.Kind.MISSING;
        boolean canScan = lastStatus.engineFound() && signaturesReady && !busy;
        quickButton.setEnabled(canScan);
        fullButton.setEnabled(canScan);
        customButton.setEnabled(true);
    }

    private JPanel statusCard() {
        JPanel card = new JPanel();
        card.setBackground(Theme.SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)
        ));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        engineLabel.setForeground(Theme.INK);
        signaturesLabel.setForeground(Theme.INK);
        lastScanLabel.setForeground(Theme.INK);
        quarantineLabel.setForeground(Theme.INK);
        watchLabel.setForeground(Theme.INK);
        firewallLabel.setForeground(Theme.INK);
        card.add(engineLabel);
        card.add(signaturesLabel);
        card.add(lastScanLabel);
        card.add(quarantineLabel);
        card.add(watchLabel);
        card.add(firewallLabel);
        return card;
    }

    private JPanel actions() {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        quickButton.putClientProperty("JButton.buttonType", "default");
        buttons.add(quickButton);
        buttons.add(fullButton);
        buttons.add(customButton);
        return buttons;
    }

    private static String signatureText(HomeStatus.Signatures signatures) {
        if (signatures == null || signatures.kind() == HomeStatus.Signatures.Kind.MISSING) {
            return Messages.get("home.signaturesMissing");
        }
        if (signatures.kind() == HomeStatus.Signatures.Kind.STALE) {
            return Messages.format("home.signaturesStale", signatures.date());
        }
        if (signatures.kind() == HomeStatus.Signatures.Kind.UNKNOWN) {
            return Messages.get("engine.signatureReadFailed");
        }
        return Messages.format("home.signatures", signatures.date());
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
}
