package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MacPacketFilterTest {
    private static final String FIXTURE = """
            pass in proto tcp from any to any port 8080
            block in proto udp from any to any port 5353
            pass in proto tcp from any to any port 9000:9002
            """;

    @Test
    void fixtureParsesAllowTcp8080BlockUdp5353AndAllowTcp9000To9002() {
        List<FirewallRule> rules = MacPacketFilter.parse(FIXTURE, true);
        assertEquals(3, rules.size());
        assertEquals(8080, rules.get(0).portFrom());
        assertEquals(8080, rules.get(0).portTo());
        assertEquals("TCP", rules.get(0).protocol());
        assertEquals("ALLOW", rules.get(0).action());
        assertEquals(5353, rules.get(1).portFrom());
        assertEquals(5353, rules.get(1).portTo());
        assertEquals("UDP", rules.get(1).protocol());
        assertEquals("BLOCK", rules.get(1).action());
        assertEquals(9000, rules.get(2).portFrom());
        assertEquals(9002, rules.get(2).portTo());
        assertEquals("TCP", rules.get(2).protocol());
        assertEquals("ALLOW", rules.get(2).action());
        assertTrue(rules.get(0).removable());
        assertTrue(rules.get(1).removable());
        assertTrue(rules.get(2).removable());
    }

    @Test
    void ruleOutsideTheAppAnchorCannotBeRemoved(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        FirewallRule systemRule = new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", false);
        IOException error = assertThrows(IOException.class, () -> firewall.remove(systemRule));
        assertFalse(error.getMessage().isBlank());
        assertTrue(runner.commands.isEmpty());
        assertFalse(Files.exists(temp.resolve("anchor.conf")));
        assertFalse(Files.exists(temp.resolve("main.conf")));
    }

    @Test
    void writePlanRefusesActivationWhenCurrentRulesDumpIsMissing(@TempDir Path temp) {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        MacPacketFilter.ActivationPlan missing = MacPacketFilter.planActivation(
                null, "pass in proto tcp from any to any port 8080\n", anchor, main);
        assertTrue(missing.refused());
        assertTrue(missing.commands().isEmpty());
        assertTrue(missing.anchorFileContents().isEmpty());
        assertTrue(missing.mainRulesFileContents().isEmpty());

        MacPacketFilter.ActivationPlan unread = MacPacketFilter.planActivation(
                "pfctl: /dev/pf: Permission denied\n",
                "pass in proto tcp from any to any port 8080\n",
                anchor,
                main);
        assertTrue(unread.refused());
        assertTrue(unread.commands().isEmpty());

        MacPacketFilter.ActivationPlan unreadTranslation = MacPacketFilter.planActivation(
                "anchor \"com.apple/*\" all\n",
                "pfctl: /dev/pf: Permission denied\n",
                "",
                "pass in proto tcp from any to any port 8080\n",
                anchor,
                main);
        assertTrue(unreadTranslation.refused());
        assertTrue(unreadTranslation.commands().isEmpty());
    }

    @Test
    void parserUsesAnchorCommentNamesAndStablePortProtocolNamesOutsideTheAnchor() {
        String named = """
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """;
        List<FirewallRule> anchorRules = MacPacketFilter.parse(named, true);
        assertEquals(1, anchorRules.size());
        assertEquals(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true), anchorRules.get(0));

        List<FirewallRule> systemRules = MacPacketFilter.parse(FIXTURE, false);
        assertEquals(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", false), systemRules.get(0));
        assertEquals(new FirewallRule("5353/udp", 5353, 5353, "UDP", "BLOCK", false), systemRules.get(1));
        assertEquals(new FirewallRule("9000:9002/tcp", 9000, 9002, "TCP", "ALLOW", false), systemRules.get(2));
    }

    @Test
    void parserSkipsOutboundRulesWithoutPortAndNonTcpUdp() {
        String extra = FIXTURE + """
                pass out proto tcp from any to any port 8080
                pass in proto tcp from any to any
                pass in proto icmp from any to any
                anchor "com.apple/*" all
                """;
        List<FirewallRule> rules = MacPacketFilter.parse(extra, false);
        assertEquals(3, rules.size());
        assertEquals("8080/tcp", rules.get(0).name());
        assertEquals("5353/udp", rules.get(1).name());
        assertEquals("9000:9002/tcp", rules.get(2).name());
    }

    @Test
    void parserReadsPfctlEqualsPortSyntax() {
        List<FirewallRule> rules = MacPacketFilter.parse(
                "pass in proto tcp from any to any port = 8080 flags S/SA keep state\n", false);
        assertEquals(1, rules.size());
        assertEquals(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", false), rules.get(0));
    }

    @Test
    void anchorFileFormatIncludesNameCommentAndFixtureSyntax() {
        String contents = MacPacketFilter.formatAnchor(List.of(
                new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true),
                new FirewallRule("ClamAV GUI Range", 9000, 9002, "TCP", "ALLOW", true)));
        assertEquals("""
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                # name=ClamAV GUI Range
                pass in proto tcp from any to any port 9000:9002
                """, contents);
    }

    @Test
    void successfulWritePlanPreservesCurrentRulesAndAddsTheAppAnchor(@TempDir Path temp) {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        String current = """
                scrub-anchor "com.apple/*" all fragment reassemble
                anchor "com.apple/*" all
                """;
        String anchorContents = """
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """;
        MacPacketFilter.ActivationPlan plan = MacPacketFilter.planActivation(current, anchorContents, anchor, main);
        assertFalse(plan.refused());
        assertEquals(anchorContents, plan.anchorFileContents());
        assertTrue(plan.mainRulesFileContents().contains("scrub-anchor \"com.apple/*\" all fragment reassemble"));
        assertTrue(plan.mainRulesFileContents().contains("anchor \"com.apple/*\" all"));
        assertTrue(plan.mainRulesFileContents().contains("anchor \"com.codeforusers.clamavgui\""));
        assertEquals(List.of(
                List.of("pfctl", "-f", main.toString()),
                List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", anchor.toString())),
                plan.commands());
        assertFalse(plan.commands().stream().flatMap(List::stream).anyMatch(part -> part.equals("-e")));
        assertFalse(plan.mainRulesFileContents().contains("/etc/pf.conf"));
    }

    @Test
    void activationDumpKeepsNatAnchorAndRdrAnchorInTheTemporaryMainRulesFile(@TempDir Path temp) {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        String filter = """
                scrub-anchor "com.apple/*" all fragment reassemble
                anchor "com.apple/*" all
                """;
        String translation = """
                nat-anchor "com.apple/*" all
                rdr-anchor "com.apple/*" all
                """;
        String queues = """
                dummynet-anchor "com.apple/*" all
                """;
        MacPacketFilter.ActivationPlan plan = MacPacketFilter.planActivation(
                filter,
                translation,
                queues,
                """
                        # name=ClamAV GUI Web
                        pass in proto tcp from any to any port 8080
                        """,
                anchor,
                main);
        assertFalse(plan.refused());
        assertTrue(plan.mainRulesFileContents().contains("nat-anchor \"com.apple/*\" all"));
        assertTrue(plan.mainRulesFileContents().contains("rdr-anchor \"com.apple/*\" all"));
        assertTrue(plan.mainRulesFileContents().contains("dummynet-anchor \"com.apple/*\" all"));
        assertTrue(plan.mainRulesFileContents().contains("scrub-anchor \"com.apple/*\" all fragment reassemble"));
        assertTrue(plan.mainRulesFileContents().contains("anchor \"com.apple/*\" all"));
        assertTrue(plan.mainRulesFileContents().contains("anchor \"com.codeforusers.clamavgui\""));
        assertFalse(plan.commands().stream().flatMap(List::stream).anyMatch(part -> part.equals("-e")));
    }

    @Test
    void newlineInRuleNameIsRejectedAndNoAnchorFileIsWritten(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        FirewallRule unsafe = new FirewallRule(
                "Web\npass in proto tcp from any to any port 22", 8080, 8080, "TCP", "ALLOW", true);
        IOException addError = assertThrows(IOException.class, () -> firewall.add(unsafe));
        assertFalse(addError.getMessage().isBlank());
        IOException removeError = assertThrows(IOException.class, () -> firewall.remove(unsafe));
        assertFalse(removeError.getMessage().isBlank());
        assertTrue(runner.commands.isEmpty());
        assertFalse(Files.exists(temp.resolve("anchor.conf")));
        assertFalse(Files.exists(temp.resolve("main.conf")));
    }

    @Test
    void readAndStatusCommandsUseSeparateArguments() {
        assertEquals(List.of("pfctl", "-s", "info"), MacPacketFilter.statusCommand());
        assertEquals(List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-sr"), MacPacketFilter.anchorRulesCommand());
        assertEquals(List.of("pfctl", "-sr"), MacPacketFilter.mainRulesCommand());
        assertEquals("com.codeforusers.clamavgui", MacPacketFilter.ANCHOR_NAME);
        assertEquals(AppPaths.dataDir().resolve("clamav-gui-pf.conf"), AppPaths.pfAnchorFile());
    }

    @Test
    void listInboundUsesInjectedRunnerAndNeverStartsPfctl(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, """
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """);
        runner.when(MacPacketFilter.mainRulesCommand(), 0, """
                pass in proto udp from any to any port 5353
                """);
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        List<FirewallRule> rules = firewall.listInbound();
        assertEquals(2, rules.size());
        assertEquals(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true), rules.get(0));
        assertEquals(new FirewallRule("5353/udp", 5353, 5353, "UDP", "ALLOW", false), rules.get(1));
        assertEquals(List.of(MacPacketFilter.anchorRulesCommand(), MacPacketFilter.mainRulesCommand()), runner.commands);
        assertFalse(runner.commands.stream().flatMap(List::stream).anyMatch(part -> part.contains("bash")));
    }

    @Test
    void permissionDeniedOnListIsNotAnEmptyRuleList(@TempDir Path temp) {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 1, "pfctl: /dev/pf: Permission denied\n");
        runner.when(MacPacketFilter.mainRulesCommand(), 1, "pfctl: /dev/pf: Permission denied\n");
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        IOException error = assertThrows(IOException.class, firewall::listInbound);
        assertTrue(error.getMessage().toLowerCase().contains("permission denied"));
    }

    @Test
    void statusMapsPermissionDeniedDisabledMissingAndReady(@TempDir Path temp) throws Exception {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        assertEquals(FirewallStatus.NEEDS_ADMIN, new MacPacketFilter(
                command -> new MacPacketFilter.CommandResult(1, "pfctl: /dev/pf: Permission denied\n"),
                anchor,
                main).status());
        assertEquals(FirewallStatus.DISABLED, new MacPacketFilter(
                command -> new MacPacketFilter.CommandResult(0, "Status: Disabled\nDebug: Urgent\n"),
                anchor,
                main).status());
        assertEquals(FirewallStatus.MISSING, new MacPacketFilter(command -> {
            throw new IOException("Cannot run program pfctl");
        }, anchor, main).status());
        assertEquals(FirewallStatus.READY, new MacPacketFilter(
                command -> new MacPacketFilter.CommandResult(0, """
                        Status: Enabled for 0 days 00:00:01           Debug: Urgent
                        """),
                anchor,
                main).status());
    }

    @Test
    void addWritesAnchorPlanThroughInjectedRunnerWithoutEnablingPf(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.statusCommand(), 0, "Status: Enabled for 0 days 00:00:01\n");
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 0, """
                scrub-anchor "com.apple/*" all fragment reassemble
                anchor "com.apple/*" all
                """);
        runner.when(MacPacketFilter.translationRulesCommand(), 0, """
                nat-anchor "com.apple/*" all
                rdr-anchor "com.apple/*" all
                """);
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "dummynet-anchor \"com.apple/*\" all\n");
        runner.when(List.of("pfctl", "-f", temp.resolve("main.conf").toString()), 0, "");
        runner.when(List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", temp.resolve("anchor.conf").toString()), 0, "");
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true));
        assertEquals("""
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """, Files.readString(temp.resolve("anchor.conf")));
        String mainContents = Files.readString(temp.resolve("main.conf"));
        assertTrue(mainContents.contains("anchor \"com.apple/*\" all"));
        assertTrue(mainContents.contains("nat-anchor \"com.apple/*\" all"));
        assertTrue(mainContents.contains("rdr-anchor \"com.apple/*\" all"));
        assertTrue(mainContents.contains("dummynet-anchor \"com.apple/*\" all"));
        assertTrue(mainContents.contains("anchor \"com.codeforusers.clamavgui\""));
        assertTrue(runner.commands.contains(MacPacketFilter.translationRulesCommand()));
        assertTrue(runner.commands.contains(MacPacketFilter.queueRulesCommand()));
        assertTrue(runner.commands.contains(List.of("pfctl", "-f", temp.resolve("main.conf").toString())));
        assertTrue(runner.commands.contains(
                List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", temp.resolve("anchor.conf").toString())));
        assertFalse(runner.commands.stream().flatMap(List::stream).anyMatch(part -> part.equals("-e")));
        assertFalse(runner.commands.stream().flatMap(List::stream).anyMatch(part -> part.contains("/etc/pf.conf")));
    }

    @Test
    void removeDeletesOnlyTheMatchingAnchorRuleWhenTcpAndUdpShareAName(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, """
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                # name=ClamAV GUI Web
                pass in proto udp from any to any port 8080
                """);
        runner.when(MacPacketFilter.mainRulesCommand(), 0, "anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 0, "nat-anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        runner.when(List.of("pfctl", "-f", temp.resolve("main.conf").toString()), 0, "");
        runner.when(List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", temp.resolve("anchor.conf").toString()), 0, "");
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        firewall.remove(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true));
        assertEquals("""
                # name=ClamAV GUI Web
                pass in proto udp from any to any port 8080
                """, Files.readString(temp.resolve("anchor.conf")));
    }

    @Test
    void addAbortsAndChangesNothingWhenMainRulesCannotBeRead(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.statusCommand(), 0, "Status: Enabled for 0 days 00:00:01\n");
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 1, "pfctl: /dev/pf: Permission denied\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 0, "nat-anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        assertThrows(IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertFalse(Files.exists(temp.resolve("anchor.conf")));
        assertFalse(Files.exists(temp.resolve("main.conf")));
        assertFalse(runner.commands.stream().anyMatch(command -> command.contains("-f")));
    }

    @Test
    void cancelledStatusReadIsNotTreatedAsAMissingFirewall(@TempDir Path temp) {
        MacPacketFilter firewall = new MacPacketFilter(command -> {
            throw new PrivilegeRunner.CancelledException("User canceled.");
        }, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        IOException error = assertThrows(IOException.class, firewall::status);
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
    }

    @Test
    void cancelledLoadRestoresPreviousAnchorFiles(@TempDir Path temp) throws Exception {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        Files.writeString(anchor, "previous-anchor\n");
        Files.writeString(main, "previous-main\n");
        RecordingRunner runner = readableRunner(temp);
        runner.fail(List.of("pfctl", "-f", main.toString()), new PrivilegeRunner.CancelledException("User canceled."));
        MacPacketFilter firewall = new MacPacketFilter(runner, anchor, main);
        IOException error = assertThrows(
                IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
        assertEquals("previous-anchor\n", Files.readString(anchor));
        assertEquals("previous-main\n", Files.readString(main));
    }

    @Test
    void cancelledAnchorLoadAfterMainLoadKeepsTheNewFiles(@TempDir Path temp) throws Exception {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        Files.writeString(anchor, "previous-anchor\n");
        Files.writeString(main, "previous-main\n");
        RecordingRunner runner = readableRunner(temp);
        runner.fail(
                List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", anchor.toString()),
                new PrivilegeRunner.CancelledException("User canceled."));
        MacPacketFilter firewall = new MacPacketFilter(runner, anchor, main);
        IOException error = assertThrows(
                IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
        assertEquals("""
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """, Files.readString(anchor));
        assertTrue(Files.readString(main).contains("anchor \"com.codeforusers.clamavgui\""));
        assertFalse(Files.readString(anchor).contains("previous-anchor"));
        assertFalse(Files.readString(main).contains("previous-main"));
    }

    @Test
    void failedAnchorLoadAfterMainLoadKeepsTheNewFiles(@TempDir Path temp) throws Exception {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        Files.writeString(anchor, "previous-anchor\n");
        Files.writeString(main, "previous-main\n");
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 0, "anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 0, "nat-anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        runner.when(List.of("pfctl", "-f", main.toString()), 0, "");
        runner.when(
                List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", anchor.toString()),
                1,
                "pfctl: anchor load failed\n");
        MacPacketFilter firewall = new MacPacketFilter(runner, anchor, main);
        IOException error = assertThrows(
                IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertTrue(error.getMessage().contains("anchor load failed"));
        assertEquals("""
                # name=ClamAV GUI Web
                pass in proto tcp from any to any port 8080
                """, Files.readString(anchor));
        assertTrue(Files.readString(main).contains("anchor \"com.codeforusers.clamavgui\""));
        assertFalse(Files.readString(anchor).contains("previous-anchor"));
        assertFalse(Files.readString(main).contains("previous-main"));
    }

    @Test
    void failedLoadBeforePfChangesRestoresMissingAnchorFiles(@TempDir Path temp) throws Exception {
        Path anchor = temp.resolve("anchor.conf");
        Path main = temp.resolve("main.conf");
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 0, "anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 0, "nat-anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        runner.when(List.of("pfctl", "-f", main.toString()), 1, "pfctl: load failed\n");
        MacPacketFilter firewall = new MacPacketFilter(runner, anchor, main);
        assertThrows(IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertFalse(Files.exists(anchor));
        assertFalse(Files.exists(main));
    }

    @Test
    void addAbortsAndChangesNothingWhenTranslationRulesCannotBeRead(@TempDir Path temp) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 0, "anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 1, "pfctl: /dev/pf: Permission denied\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        MacPacketFilter firewall = new MacPacketFilter(runner, temp.resolve("anchor.conf"), temp.resolve("main.conf"));
        assertThrows(IOException.class,
                () -> firewall.add(new FirewallRule("ClamAV GUI Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertFalse(Files.exists(temp.resolve("anchor.conf")));
        assertFalse(Files.exists(temp.resolve("main.conf")));
        assertFalse(runner.commands.stream().anyMatch(command -> command.contains("-f")));
    }

    private static RecordingRunner readableRunner(Path temp) {
        RecordingRunner runner = new RecordingRunner();
        runner.when(MacPacketFilter.anchorRulesCommand(), 0, "");
        runner.when(MacPacketFilter.mainRulesCommand(), 0, "anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.translationRulesCommand(), 0, "nat-anchor \"com.apple/*\" all\n");
        runner.when(MacPacketFilter.queueRulesCommand(), 0, "");
        runner.when(List.of("pfctl", "-f", temp.resolve("main.conf").toString()), 0, "");
        runner.when(List.of("pfctl", "-a", "com.codeforusers.clamavgui", "-f", temp.resolve("anchor.conf").toString()), 0, "");
        return runner;
    }

    private static final class RecordingRunner implements MacPacketFilter.Runner {
        private final List<List<String>> commands = new ArrayList<>();
        private final List<Expectation> expectations = new ArrayList<>();
        private final List<Failure> failures = new ArrayList<>();

        private void when(List<String> command, int exitCode, String output) {
            expectations.add(new Expectation(List.copyOf(command), new MacPacketFilter.CommandResult(exitCode, output)));
        }

        private void fail(List<String> command, IOException error) {
            failures.add(new Failure(List.copyOf(command), error));
        }

        @Override
        public MacPacketFilter.CommandResult run(List<String> command) throws IOException {
            commands.add(List.copyOf(command));
            for (Failure failure : failures) {
                if (failure.command.equals(command)) {
                    throw failure.error;
                }
            }
            for (Expectation expectation : expectations) {
                if (expectation.command.equals(command)) {
                    return expectation.result;
                }
            }
            return new MacPacketFilter.CommandResult(0, "");
        }

        private record Expectation(List<String> command, MacPacketFilter.CommandResult result) {
        }

        private record Failure(List<String> command, IOException error) {
        }
    }
}
