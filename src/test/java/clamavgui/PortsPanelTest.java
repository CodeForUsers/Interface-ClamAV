package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PortsPanelTest {
    @BeforeEach
    void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void disabledMissingAndNeedsAdminShowTranslatedSentencesWithoutInventedRows() {
        assertStatus(FirewallStatus.DISABLED, "ports.disabled", false);
        assertStatus(FirewallStatus.MISSING, "ports.missing", false);
        assertStatus(FirewallStatus.NEEDS_ADMIN, "ports.needsAdmin", true);
    }

    @Test
    void removeStaysDisabledWhenTheSelectedRuleIsNotRemovable() {
        MemoryFirewall firewall = new MemoryFirewall();
        PortsPanel panel = panel(firewall, true);
        try {
            firewall.add(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", false));
            firewall.add(new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        panel.refresh();
        panel.selectRow(0);
        assertFalse(panel.removeEnabled());
        panel.selectRow(1);
        assertTrue(panel.removeEnabled());
    }

    @Test
    void bothProtocolConfirmationNamesTcpAndUdp() {
        RecordingConfirmer confirmer = new RecordingConfirmer(false);
        PortsPanel panel = new PortsPanel(new MemoryFirewall(), confirmer, parent -> null);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "BOTH", "ALLOW");
        assertEquals(1, confirmer.messages.size());
        String confirmation = confirmer.messages.get(0);
        assertTrue(confirmation.contains("TCP"));
        assertTrue(confirmation.contains("UDP"));
        assertTrue(confirmation.contains("Web"));
        assertEquals(0, panel.rowCount());
    }

    @Test
    void cancelledConfirmationDoesNotAddARule() throws Exception {
        MemoryFirewall firewall = new MemoryFirewall();
        PortsPanel panel = panel(firewall, false);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertTrue(firewall.listInbound().isEmpty());
        assertEquals(0, panel.rowCount());
    }

    @Test
    void failedWriteKeepsThePreviousListAndShowsTheSystemText() throws Exception {
        MemoryFirewall firewall = new MemoryFirewall();
        firewall.add(new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true));
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        assertEquals(1, panel.rowCount());
        firewall.failNextWrite();
        panel.attemptAdd("Dns", "53", "53", "UDP", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("Web", panel.listedRules().get(0).name());
        assertTrue(panel.statusText().contains("simulated write failure"));
        assertFalse(panel.statusText().contains("ports.commandFailed"));
    }

    @Test
    void cancelledElevationChangesNothingAndShowsTheTranslatedSentence() {
        CancelFirewall firewall = new CancelFirewall();
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(0, panel.rowCount());
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
    }

    @Test
    void bothAddRereadsTheListWhenTheSecondWriteFails() {
        PartialFirewall firewall = new PartialFirewall(false);
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "BOTH", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("TCP", panel.listedRules().get(0).protocol());
        assertTrue(panel.statusText().contains("second write failed"));
    }

    @Test
    void bothAddRereadsTheListWhenTheSecondWriteIsCancelled() {
        PartialFirewall firewall = new PartialFirewall(true);
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "BOTH", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("TCP", panel.listedRules().get(0).protocol());
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
    }

    @Test
    void languageRefreshUpdatesPortsLabelsAndStatusSentences() throws Exception {
        PortsPanel panel = panel(new StatusFirewall(FirewallStatus.NEEDS_ADMIN), true);
        panel.refresh();
        assertEquals(Messages.get("ports.needsAdmin"), panel.statusText());
        Messages.install(AppLanguage.EN);
        panel.refreshLanguage();
        assertEquals("Reading the rules requires administrator permission.", panel.statusText());
        assertEquals("Add rule", Messages.get("ports.add"));
    }

    @Test
    void selectingTheBackendByOsDoesNotWriteARule() {
        FirewallBackend backend = FirewallCommands.forCurrentOs();
        PortsPanel panel = new PortsPanel(backend, (parent, title, message) -> false, parent -> null);
        assertEquals(0, panel.rowCount());
    }

    @Test
    void cancelledElevatedReadShowsAdminCancelledAndKeepsRetryAvailable() {
        FirewallCommands.ManagedFirewall backend = new FirewallCommands.ManagedFirewall(
                new StatusFirewall(FirewallStatus.NEEDS_ADMIN),
                new CancelledReadFirewall());
        PortsPanel panel = panel(backend, true);
        panel.refresh();
        assertEquals(Messages.get("ports.needsAdmin"), panel.statusText());
        assertTrue(panel.retryVisible());
        panel.retryWithAdministrator();
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
        assertFalse(panel.statusText().equals(Messages.get("ports.missing")));
        assertFalse(panel.statusText().equals(Messages.get("ports.needsAdmin")));
        assertTrue(panel.retryVisible());
        assertEquals(0, panel.rowCount());
    }

    @Test
    void firewalldListAuthorizationFailedShowsNeedsAdminAndRetry() {
        LinuxFirewall.Runner runner = command -> {
            if (command.equals(LinuxFirewall.ufwStatusCommand())) {
                return new LinuxFirewall.CommandResult(0, "Status: inactive\n");
            }
            if (command.equals(LinuxFirewall.firewalldStateCommand())) {
                return new LinuxFirewall.CommandResult(0, "running\n");
            }
            if (command.equals(LinuxFirewall.firewalldListPortsCommand())
                    || command.equals(LinuxFirewall.firewalldListRichRulesCommand())) {
                return new LinuxFirewall.CommandResult(1, "Authorization failed.\n");
            }
            return new LinuxFirewall.CommandResult(0, "");
        };
        PortsPanel panel = panel(new LinuxFirewall(runner), true);
        panel.refresh();
        assertEquals(Messages.get("ports.needsAdmin"), panel.statusText());
        assertTrue(panel.retryVisible());
        assertEquals(0, panel.rowCount());
        assertFalse(panel.statusText().contains(Messages.get("ports.commandFailed").replace("{0}", "").trim()));
    }

    @Test
    void cancelledWriteThatAlreadyChangedTheFirewallRereadsTheList() {
        MutatingWriteFirewall firewall = new MutatingWriteFirewall(true);
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        assertEquals(0, panel.rowCount());
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("Web", panel.listedRules().get(0).name());
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
    }

    @Test
    void failedWriteThatAlreadyChangedTheFirewallRereadsTheList() {
        MutatingWriteFirewall firewall = new MutatingWriteFirewall(false);
        PortsPanel panel = panel(firewall, true);
        panel.refresh();
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("Web", panel.listedRules().get(0).name());
        assertTrue(panel.statusText().contains("reload failed after permanent write"));
    }

    @Test
    void firewalldReloadCancelAfterPermanentWriteRereadsTheList() {
        FirewallRule allow = new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true);
        List<FirewallRule> visible = new ArrayList<>();
        LinuxFirewall.Runner runner = command -> {
            if (command.equals(LinuxFirewall.ufwStatusCommand())) {
                return new LinuxFirewall.CommandResult(0, "Status: inactive\n");
            }
            if (command.equals(LinuxFirewall.firewalldStateCommand())) {
                return new LinuxFirewall.CommandResult(0, "running\n");
            }
            if (command.equals(LinuxFirewall.firewalldListPortsCommand())) {
                if (visible.isEmpty()) {
                    return new LinuxFirewall.CommandResult(0, "");
                }
                return new LinuxFirewall.CommandResult(0, "80/tcp\n");
            }
            if (command.equals(LinuxFirewall.firewalldListRichRulesCommand())) {
                return new LinuxFirewall.CommandResult(0, "");
            }
            if (command.equals(LinuxFirewall.firewalldAddAllowCommand(allow))
                    || command.equals(LinuxFirewall.firewalldAddAllowCommand(
                            new FirewallRule("80/tcp", 80, 80, "TCP", "ALLOW", true)))) {
                visible.add(allow);
                return new LinuxFirewall.CommandResult(0, "success\n");
            }
            if (command.equals(LinuxFirewall.firewalldReloadCommand())) {
                throw new PrivilegeRunner.CancelledException("Request dismissed");
            }
            return new LinuxFirewall.CommandResult(0, "");
        };
        PortsPanel panel = panel(new LinuxFirewall(runner), true);
        panel.refresh();
        assertEquals(0, panel.rowCount());
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("80/tcp", panel.listedRules().get(0).name());
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
    }

    @Test
    void macAnchorLoadCancelAfterMainLoadRereadsTheList(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws Exception {
        java.nio.file.Path anchor = temp.resolve("anchor.conf");
        java.nio.file.Path main = temp.resolve("main.conf");
        List<FirewallRule> visible = new ArrayList<>();
        MacPacketFilter.Runner runner = command -> {
            if (command.equals(MacPacketFilter.statusCommand())) {
                return new MacPacketFilter.CommandResult(0, "Status: Enabled for 0 days 00:00:01\n");
            }
            if (command.equals(MacPacketFilter.anchorRulesCommand())) {
                if (visible.isEmpty()) {
                    return new MacPacketFilter.CommandResult(0, "");
                }
                return new MacPacketFilter.CommandResult(0, """
                        # name=Web
                        pass in proto tcp from any to any port 80
                        """);
            }
            if (command.equals(MacPacketFilter.mainRulesCommand())) {
                return new MacPacketFilter.CommandResult(0, "anchor \"com.apple/*\" all\n");
            }
            if (command.equals(MacPacketFilter.translationRulesCommand())) {
                return new MacPacketFilter.CommandResult(0, "nat-anchor \"com.apple/*\" all\n");
            }
            if (command.equals(MacPacketFilter.queueRulesCommand())) {
                return new MacPacketFilter.CommandResult(0, "");
            }
            if (command.equals(MacPacketFilter.loadMainCommand(main))) {
                visible.add(new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true));
                return new MacPacketFilter.CommandResult(0, "");
            }
            if (command.equals(MacPacketFilter.loadAnchorCommand(anchor))) {
                throw new PrivilegeRunner.CancelledException("User canceled.");
            }
            return new MacPacketFilter.CommandResult(0, "");
        };
        PortsPanel panel = panel(new MacPacketFilter(runner, anchor, main), true);
        panel.refresh();
        assertEquals(0, panel.rowCount());
        panel.attemptAdd("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(1, panel.rowCount());
        assertEquals("Web", panel.listedRules().get(0).name());
        assertEquals(Messages.get("ports.adminCancelled"), panel.statusText());
        assertTrue(java.nio.file.Files.readString(anchor).contains("name=Web"));
    }

    private static void assertStatus(FirewallStatus status, String key, boolean retry) {
        PortsPanel panel = panel(new StatusFirewall(status), true);
        panel.refresh();
        assertEquals(Messages.get(key), panel.statusText());
        assertEquals(0, panel.rowCount());
        assertEquals(retry, panel.retryVisible());
        assertFalse(panel.removeEnabled());
    }

    private static PortsPanel panel(FirewallBackend backend, boolean accept) {
        return new PortsPanel(backend, (parent, title, message) -> accept, parent -> null);
    }

    private static final class RecordingConfirmer implements PortsPanel.Confirmer {
        private final boolean accept;
        private final List<String> messages = new ArrayList<>();

        private RecordingConfirmer(boolean accept) {
            this.accept = accept;
        }

        @Override
        public boolean confirm(java.awt.Component parent, String title, String message) {
            messages.add(message);
            return accept;
        }
    }

    private static final class StatusFirewall implements FirewallBackend {
        private final FirewallStatus status;

        private StatusFirewall(FirewallStatus status) {
            this.status = status;
        }

        @Override
        public FirewallStatus status() {
            return status;
        }

        @Override
        public List<FirewallRule> listInbound() {
            return List.of(new FirewallRule("invented", 1, 1, "TCP", "ALLOW", true));
        }

        @Override
        public void add(FirewallRule rule) {
        }

        @Override
        public void remove(FirewallRule rule) {
        }
    }

    private static final class CancelFirewall implements FirewallBackend {
        @Override
        public FirewallStatus status() {
            return FirewallStatus.READY;
        }

        @Override
        public List<FirewallRule> listInbound() {
            return List.of();
        }

        @Override
        public void add(FirewallRule rule) throws IOException {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        }

        @Override
        public void remove(FirewallRule rule) throws IOException {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        }
    }

    private static final class PartialFirewall implements FirewallBackend {
        private final List<FirewallRule> rules = new ArrayList<>();
        private final boolean cancelSecond;
        private int writes;

        private PartialFirewall(boolean cancelSecond) {
            this.cancelSecond = cancelSecond;
        }

        @Override
        public FirewallStatus status() {
            return FirewallStatus.READY;
        }

        @Override
        public List<FirewallRule> listInbound() {
            return List.copyOf(rules);
        }

        @Override
        public void add(FirewallRule rule) throws IOException {
            writes++;
            if (writes == 2) {
                if (cancelSecond) {
                    throw new PrivilegeRunner.CancelledException("User canceled.");
                }
                throw new IOException("second write failed");
            }
            rules.add(rule);
        }

        @Override
        public void remove(FirewallRule rule) {
        }
    }

    private static final class CancelledReadFirewall implements FirewallBackend {
        @Override
        public FirewallStatus status() throws IOException {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        }

        @Override
        public List<FirewallRule> listInbound() throws IOException {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        }

        @Override
        public void add(FirewallRule rule) {
        }

        @Override
        public void remove(FirewallRule rule) {
        }
    }

    private static final class MutatingWriteFirewall implements FirewallBackend {
        private final List<FirewallRule> rules = new ArrayList<>();
        private final boolean cancel;

        private MutatingWriteFirewall(boolean cancel) {
            this.cancel = cancel;
        }

        @Override
        public FirewallStatus status() {
            return FirewallStatus.READY;
        }

        @Override
        public List<FirewallRule> listInbound() {
            return List.copyOf(rules);
        }

        @Override
        public void add(FirewallRule rule) throws IOException {
            rules.add(rule);
            if (cancel) {
                throw new PrivilegeRunner.CancelledException("User canceled.");
            }
            throw new IOException("reload failed after permanent write");
        }

        @Override
        public void remove(FirewallRule rule) {
        }
    }
}
