package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WindowsFirewallTest {
    private static final String FIXTURE = """
            Rule Name:                            ClamAV GUI Web
            ----------------------------------------------------------------------
            Enabled:                              Yes
            Direction:                            In
            Protocol:                             TCP
            LocalPort:                            8080
            Action:                               Allow

            Rule Name:                            ClamAV GUI Block
            ----------------------------------------------------------------------
            Enabled:                              Yes
            Direction:                            In
            Protocol:                             UDP
            LocalPort:                            5353
            Action:                               Block
            """;

    @Test
    void fixtureYieldsAllowAndBlockInboundPortRules() {
        List<FirewallRule> rules = WindowsFirewall.parse(FIXTURE);
        assertEquals(2, rules.size());
        assertEquals(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true), rules.get(0));
        assertEquals(new FirewallRule("ClamAV GUI Block", 5353, 5353, "UDP", "BLOCK", true), rules.get(1));
    }

    @Test
    void addCommandKeepsInboundRangeAndRuleNameAsOwnArgument() {
        FirewallRule rule = new FirewallRule("ClamAV GUI Range", 8000, 8010, "TCP", "ALLOW", true);
        List<String> command = WindowsFirewall.addCommand(rule);
        assertEquals(List.of(
                "netsh",
                "advfirewall",
                "firewall",
                "add",
                "rule",
                "name=ClamAV GUI Range",
                "dir=in",
                "action=allow",
                "protocol=TCP",
                "localport=8000-8010"), command);
        assertTrue(command.contains("dir=in"));
        assertTrue(command.contains("localport=8000-8010"));
        assertEquals("name=ClamAV GUI Range", command.get(5));
        assertFalse(command.stream().anyMatch(part -> part.contains(" ") && !part.startsWith("name=")));
    }

    @Test
    void parserIgnoresOutboundAnyRpcAndOtherProtocols() {
        String extra = FIXTURE + """

                Rule Name:                            Outbound Web
                ----------------------------------------------------------------------
                Enabled:                              Yes
                Direction:                            Out
                Protocol:                             TCP
                LocalPort:                            8080
                Action:                               Allow

                Rule Name:                            Any Port
                ----------------------------------------------------------------------
                Enabled:                              Yes
                Direction:                            In
                Protocol:                             TCP
                LocalPort:                            Any
                Action:                               Allow

                Rule Name:                            Rpc Rule
                ----------------------------------------------------------------------
                Enabled:                              Yes
                Direction:                            In
                Protocol:                             TCP
                LocalPort:                            RPC
                Action:                               Allow

                Rule Name:                            Icmp Rule
                ----------------------------------------------------------------------
                Enabled:                              Yes
                Direction:                            In
                Protocol:                             ICMPv4
                LocalPort:                            8
                Action:                               Allow
                """;
        List<FirewallRule> rules = WindowsFirewall.parse(extra);
        assertEquals(2, rules.size());
        assertEquals("ClamAV GUI Web", rules.get(0).name());
        assertEquals("ClamAV GUI Block", rules.get(1).name());
    }

    @Test
    void parserReadsSpanishLabelsAndPortRange() {
        String spanish = """
                Nombre de regla:                      Rango Web
                ----------------------------------------------------------------------
                Dirección:                            Entrada
                Protocolo:                            TCP
                Puerto local:                         8000-8010
                Acción:                               Permitir

                Nombre de regla:                      Salida
                ----------------------------------------------------------------------
                Dirección:                            Salida
                Protocolo:                            UDP
                Puerto local:                         53
                Acción:                               Bloquear
                """;
        List<FirewallRule> rules = WindowsFirewall.parse(spanish);
        assertEquals(1, rules.size());
        assertEquals(new FirewallRule("Rango Web", 8000, 8010, "TCP", "ALLOW", true), rules.get(0));
    }

    @Test
    void spanishCp850BytesDecodeThroughLiveDecoderToInboundRule() {
        String spanish = """
                Nombre de regla:                      Rango Web
                ----------------------------------------------------------------------
                Dirección:                            Entrada
                Protocolo:                            TCP
                Puerto local:                         8080
                Acción:                               Permitir
                """;
        Charset cp850 = Charset.forName("IBM850");
        byte[] bytes = spanish.getBytes(cp850);
        String decoded = WindowsFirewall.decodeLiveOutput(bytes, cp850);
        assertTrue(decoded.contains("Dirección"));
        assertTrue(decoded.contains("Acción"));
        List<FirewallRule> rules = WindowsFirewall.parse(decoded);
        assertEquals(1, rules.size());
        assertEquals(new FirewallRule("Rango Web", 8080, 8080, "TCP", "ALLOW", true), rules.get(0));
    }

    @Test
    void readAndDeleteCommandsUseSeparateArguments() {
        assertEquals(List.of("netsh", "advfirewall", "firewall", "show", "rule", "name=all", "dir=in"),
                WindowsFirewall.readCommand());
        FirewallRule rule = new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true);
        assertEquals(List.of(
                "netsh",
                "advfirewall",
                "firewall",
                "delete",
                "rule",
                "name=ClamAV GUI Web",
                "dir=in",
                "protocol=TCP",
                "localport=8080"),
                WindowsFirewall.deleteCommand(rule));
        List<String> single = WindowsFirewall.addCommand(
                new FirewallRule("ClamAV GUI Web", 8080, 8080, "UDP", "BLOCK", true));
        assertTrue(single.contains("localport=8080"));
        assertTrue(single.contains("action=block"));
        assertTrue(single.contains("protocol=UDP"));
        assertFalse(single.contains("localport=8080-8080"));
    }

    @Test
    void deleteCommandTargetsOnlyTheSelectedInboundRow() {
        FirewallRule tcp = new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true);
        FirewallRule udp = new FirewallRule("ClamAV GUI Web", 8080, 8080, "UDP", "ALLOW", true);
        List<String> command = WindowsFirewall.deleteCommand(tcp);
        assertTrue(command.contains("dir=in"));
        assertTrue(command.contains("protocol=TCP"));
        assertTrue(command.contains("localport=8080"));
        assertEquals("name=ClamAV GUI Web", command.get(5));
        assertFalse(command.contains("dir=out"));
        assertFalse(command.contains("protocol=UDP"));
        assertTrue(command.size() > 6);
        assertTrue(deleteWouldMatch(command, "ClamAV GUI Web", "in", "TCP", "8080"));
        assertFalse(deleteWouldMatch(command, "ClamAV GUI Web", "out", "TCP", "8080"));
        assertFalse(deleteWouldMatch(command, "ClamAV GUI Web", "in", "UDP", "8080"));
        assertFalse(deleteWouldMatch(WindowsFirewall.deleteCommand(udp), "ClamAV GUI Web", "in", "TCP", "8080"));
        FirewallRule range = new FirewallRule("ClamAV GUI Range", 8000, 8010, "TCP", "ALLOW", true);
        List<String> rangeCommand = WindowsFirewall.deleteCommand(range);
        assertTrue(rangeCommand.contains("dir=in"));
        assertTrue(rangeCommand.contains("protocol=TCP"));
        assertTrue(rangeCommand.contains("localport=8000-8010"));
        assertFalse(rangeCommand.stream().anyMatch(part -> part.contains(" ") && !part.startsWith("name=")));
    }

    @Test
    void listInboundUsesInjectedRunnerAndNeverStartsNetsh() throws Exception {
        RecordingRunner runner = new RecordingRunner(new WindowsFirewall.CommandResult(0, FIXTURE));
        WindowsFirewall firewall = new WindowsFirewall(runner);
        List<FirewallRule> rules = firewall.listInbound();
        assertEquals(2, rules.size());
        assertEquals(List.of(WindowsFirewall.readCommand()), runner.commands);
        assertTrue(rules.get(0).removable());
        assertTrue(rules.get(1).removable());
    }

    @Test
    void addAndRemovePassCommandsToInjectedRunner() throws Exception {
        RecordingRunner runner = new RecordingRunner(new WindowsFirewall.CommandResult(0, "Ok."));
        WindowsFirewall firewall = new WindowsFirewall(runner);
        FirewallRule rule = new FirewallRule("ClamAV GUI Range", 8000, 8010, "TCP", "ALLOW", true);
        firewall.add(rule);
        firewall.remove(rule);
        assertEquals(WindowsFirewall.addCommand(rule), runner.commands.get(0));
        assertEquals(WindowsFirewall.deleteCommand(rule), runner.commands.get(1));
    }

    @Test
    void statusUsesInjectedOutputWithoutALiveWindowsRun() throws Exception {
        assertEquals(FirewallStatus.MISSING, new WindowsFirewall(command -> {
            throw new IOException("Cannot run program netsh");
        }).status());
        assertEquals(FirewallStatus.MISSING, new WindowsFirewall(
                command -> new WindowsFirewall.CommandResult(1, "The following command was not found")).status());
        assertEquals(FirewallStatus.DISABLED, new WindowsFirewall(
                command -> new WindowsFirewall.CommandResult(0, """
                        Domain Profile Settings:
                        ----------------------------------------------------------------------
                        State                                 OFF
                        """)).status());
        assertEquals(FirewallStatus.NEEDS_ADMIN, new WindowsFirewall(
                command -> new WindowsFirewall.CommandResult(1,
                        "The requested operation requires elevation.")).status());
        assertEquals(FirewallStatus.READY, new WindowsFirewall(
                command -> new WindowsFirewall.CommandResult(0, """
                        Domain Profile Settings:
                        ----------------------------------------------------------------------
                        State                                 ON
                        """)).status());
        assertEquals(FirewallStatus.DISABLED, new WindowsFirewall(
                command -> new WindowsFirewall.CommandResult(0, """
                        Configuración del perfil de dominio:
                        ----------------------------------------------------------------------
                        Estado                                DESACTIVAR
                        """)).status());
    }

    @Test
    void cancelledStatusReadIsNotTreatedAsAMissingFirewall() {
        WindowsFirewall firewall = new WindowsFirewall(command -> {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        });
        IOException error = assertThrows(IOException.class, firewall::status);
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
    }

    private static boolean deleteWouldMatch(
            List<String> command, String name, String direction, String protocol, String localPort) {
        return matchesFilter(command, "name=", name)
                && matchesFilter(command, "dir=", direction)
                && matchesFilter(command, "protocol=", protocol)
                && matchesFilter(command, "localport=", localPort);
    }

    private static boolean matchesFilter(List<String> command, String prefix, String actual) {
        for (String part : command) {
            if (part.regionMatches(true, 0, prefix, 0, prefix.length())) {
                return part.substring(prefix.length()).equalsIgnoreCase(actual);
            }
        }
        return true;
    }

    private static final class RecordingRunner implements WindowsFirewall.Runner {
        private final List<List<String>> commands = new ArrayList<>();
        private final WindowsFirewall.CommandResult result;

        private RecordingRunner(WindowsFirewall.CommandResult result) {
            this.result = result;
        }

        @Override
        public WindowsFirewall.CommandResult run(List<String> command) {
            commands.add(List.copyOf(command));
            return result;
        }
    }
}
