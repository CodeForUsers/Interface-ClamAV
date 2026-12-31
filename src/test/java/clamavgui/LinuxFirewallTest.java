package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LinuxFirewallTest {
    private static final String UFW_FIXTURE = """
            Status: active

                 To                         Action      From
                 --                         ------      ----
            [ 1] 22/tcp                     ALLOW IN    Anywhere
            [ 2] 8080/tcp                   ALLOW IN    Anywhere
            [ 3] 5353/udp                   DENY IN     Anywhere
            [ 4] 22/tcp (v6)                ALLOW IN    Anywhere (v6)
            """;

    private static final String FIREWALLD_PORTS = """
            8080/tcp
            """;

    private static final String FIREWALLD_RICH_RULES = """
            rule port port="5353" protocol="udp" drop
            """;

    @Test
    void ufwFixtureYieldsSshAllow8080AllowAnd5353DenyAndSkipsIpv6() {
        List<FirewallRule> rules = LinuxFirewall.parseUfw(UFW_FIXTURE);
        assertEquals(3, rules.size());
        assertEquals(new FirewallRule("22/tcp", 22, 22, "TCP", "ALLOW", true), rules.get(0));
        assertEquals(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", true), rules.get(1));
        assertEquals(new FirewallRule("5353/udp", 5353, 5353, "UDP", "BLOCK", true), rules.get(2));
        assertFalse(rules.stream().anyMatch(rule -> rule.name().contains("v6")));
    }

    @Test
    void firewalldFixturesYieldOneAllowAndOneBlock() {
        List<FirewallRule> allows = LinuxFirewall.parseFirewalldPorts(FIREWALLD_PORTS);
        List<FirewallRule> blocks = LinuxFirewall.parseFirewalldRichRules(FIREWALLD_RICH_RULES);
        assertEquals(1, allows.size());
        assertEquals(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", true), allows.get(0));
        assertEquals(1, blocks.size());
        assertEquals(new FirewallRule("5353/udp", 5353, 5353, "UDP", "BLOCK", true), blocks.get(0));
    }

    @Test
    void missingUfwAndStoppedFirewalldProduceMissing() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), () -> {
            throw new IOException("Cannot run program ufw");
        });
        runner.when(LinuxFirewall.firewalldStateCommand(), 1, "not running\n");
        assertEquals(FirewallStatus.MISSING, new LinuxFirewall(runner).status());
        assertEquals(List.of(LinuxFirewall.ufwStatusCommand(), LinuxFirewall.firewalldStateCommand()), runner.commands);
        assertFalse(runner.liveProcessStarted);
    }

    @Test
    void ufwRangeTokenStoresPortFromAndPortTo() {
        List<FirewallRule> rules = LinuxFirewall.parseUfw("""
                Status: active

                     To                         Action      From
                     --                         ------      ----
                [ 1] 8000:8010/tcp              ALLOW IN    Anywhere
                [ 2] 8000:8010/tcp (v6)         ALLOW IN    Anywhere (v6)
                """);
        assertEquals(1, rules.size());
        assertEquals(new FirewallRule("8000:8010/tcp", 8000, 8010, "TCP", "ALLOW", true), rules.get(0));
    }

    @Test
    void commandBuildersKeepArgumentsSeparate() {
        assertEquals(List.of("ufw", "status"), LinuxFirewall.ufwStatusCommand());
        assertEquals(List.of("ufw", "status", "numbered"), LinuxFirewall.ufwListCommand());
        assertEquals(List.of("firewall-cmd", "--state"), LinuxFirewall.firewalldStateCommand());
        assertEquals(List.of("firewall-cmd", "--list-ports"), LinuxFirewall.firewalldListPortsCommand());
        assertEquals(List.of("firewall-cmd", "--list-rich-rules"), LinuxFirewall.firewalldListRichRulesCommand());

        FirewallRule singleAllow = new FirewallRule("Web", 8080, 8080, "TCP", "ALLOW", true);
        FirewallRule rangeAllow = new FirewallRule("Range", 8000, 8010, "TCP", "ALLOW", true);
        FirewallRule block = new FirewallRule("Block", 8080, 8080, "TCP", "BLOCK", true);
        assertEquals(List.of("ufw", "allow", "8080/tcp"), LinuxFirewall.ufwAddCommand(singleAllow));
        assertEquals(List.of("ufw", "allow", "8000:8010/tcp"), LinuxFirewall.ufwAddCommand(rangeAllow));
        assertEquals(List.of("ufw", "deny", "8080/tcp"), LinuxFirewall.ufwAddCommand(block));
        assertEquals(List.of("ufw", "--force", "delete", "2"), LinuxFirewall.ufwDeleteCommand(2));

        assertEquals(List.of("firewall-cmd", "--permanent", "--add-port=8080/tcp"),
                LinuxFirewall.firewalldAddAllowCommand(singleAllow));
        assertEquals(List.of("firewall-cmd", "--permanent", "--add-port=8000-8010/tcp"),
                LinuxFirewall.firewalldAddAllowCommand(rangeAllow));
        assertEquals(List.of(
                "firewall-cmd",
                "--permanent",
                "--add-rich-rule=rule port port=\"8080\" protocol=\"tcp\" drop"),
                LinuxFirewall.firewalldAddBlockCommand(block));
        assertEquals(List.of("firewall-cmd", "--reload"), LinuxFirewall.firewalldReloadCommand());

        assertFalse(LinuxFirewall.ufwAddCommand(singleAllow).stream().anyMatch(part -> part.contains("bash")));
        assertEquals(3, LinuxFirewall.firewalldAddBlockCommand(block).size());
        assertTrue(LinuxFirewall.firewalldAddBlockCommand(block).get(2).startsWith("--add-rich-rule="));
    }

    @Test
    void prefersActiveUfwOverFirewalld() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: active\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        assertEquals(FirewallStatus.READY, new LinuxFirewall(runner).status());
        assertEquals(List.of(LinuxFirewall.ufwStatusCommand()), runner.commands);
    }

    @Test
    void inactiveUfwFallsThroughToRunningFirewalld() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        runner.when(LinuxFirewall.firewalldListPortsCommand(), 0, "");
        runner.when(LinuxFirewall.firewalldListRichRulesCommand(), 0, "");
        assertEquals(FirewallStatus.READY, new LinuxFirewall(runner).status());
        assertEquals(List.of(
                LinuxFirewall.ufwStatusCommand(),
                LinuxFirewall.firewalldStateCommand(),
                LinuxFirewall.firewalldListPortsCommand(),
                LinuxFirewall.firewalldListRichRulesCommand()), runner.commands);
    }

    @Test
    void permissionDeniedOnUfwStatusIsNeedsAdmin() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 1, "ERROR: You need to be root to run this script\n");
        assertEquals(FirewallStatus.NEEDS_ADMIN, new LinuxFirewall(runner).status());
    }

    @Test
    void listInboundUsesInjectedRunnerAndNeverStartsUfw() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: active\n");
        runner.when(LinuxFirewall.ufwListCommand(), 0, UFW_FIXTURE);
        LinuxFirewall firewall = new LinuxFirewall(runner);
        List<FirewallRule> rules = firewall.listInbound();
        assertEquals(3, rules.size());
        assertEquals("22/tcp", rules.get(0).name());
        assertEquals("8080/tcp", rules.get(1).name());
        assertEquals("5353/udp", rules.get(2).name());
        assertTrue(runner.commands.contains(LinuxFirewall.ufwListCommand()));
        assertFalse(runner.liveProcessStarted);
        assertFalse(runner.commands.stream().flatMap(List::stream).anyMatch(part -> part.contains("bash")));
    }

    @Test
    void permissionDeniedOnListIsNotAnEmptyRuleList() {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: active\n");
        runner.when(LinuxFirewall.ufwListCommand(), 1, "ERROR: You need to be root to run this script\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        IOException error = assertThrows(IOException.class, firewall::listInbound);
        assertTrue(error.getMessage().toLowerCase().contains("root"));
    }

    @Test
    void permissionDeniedOnStatusIsNotAnEmptyRuleList() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 1, "ERROR: You need to be root to run this script\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        IOException error = assertThrows(IOException.class, firewall::listInbound);
        assertTrue(error.getMessage().toLowerCase().contains("root"));
        assertEquals(FirewallStatus.NEEDS_ADMIN, firewall.status());
    }

    @Test
    void firewalldListCombinesPortsAndRichRulesThroughInjectedRunner() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        runner.when(LinuxFirewall.firewalldListPortsCommand(), 0, FIREWALLD_PORTS);
        runner.when(LinuxFirewall.firewalldListRichRulesCommand(), 0, FIREWALLD_RICH_RULES);
        List<FirewallRule> rules = new LinuxFirewall(runner).listInbound();
        assertEquals(2, rules.size());
        assertEquals(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", true), rules.get(0));
        assertEquals(new FirewallRule("5353/udp", 5353, 5353, "UDP", "BLOCK", true), rules.get(1));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldListPortsCommand()));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldListRichRulesCommand()));
        assertFalse(runner.liveProcessStarted);
    }

    @Test
    void ufwDeleteRereadsNumberedListAndUsesTheCurrentNumber() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: active\n");
        runner.whenSequence(LinuxFirewall.ufwListCommand(),
                new LinuxFirewall.CommandResult(0, """
                        Status: active

                             To                         Action      From
                             --                         ------      ----
                        [ 1] 22/tcp                     ALLOW IN    Anywhere
                        [ 2] 8080/tcp                   ALLOW IN    Anywhere
                        [ 3] 5353/udp                   DENY IN     Anywhere
                        """),
                new LinuxFirewall.CommandResult(0, """
                        Status: active

                             To                         Action      From
                             --                         ------      ----
                        [ 1] 8080/tcp                   ALLOW IN    Anywhere
                        [ 2] 5353/udp                   DENY IN     Anywhere
                        """));
        runner.when(LinuxFirewall.ufwDeleteCommand(1), 0, "Rule deleted\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        List<FirewallRule> firstList = firewall.listInbound();
        assertEquals("8080/tcp", firstList.get(1).name());
        firewall.remove(new FirewallRule("8080/tcp", 8080, 8080, "TCP", "ALLOW", true));
        assertEquals(LinuxFirewall.ufwDeleteCommand(1), runner.commands.get(runner.commands.size() - 1));
        assertFalse(runner.commands.contains(LinuxFirewall.ufwDeleteCommand(2)));
        assertFalse(runner.liveProcessStarted);
    }

    @Test
    void addReusesTheDetectedToolAndKeepsWriteArgumentsSeparate() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: active\n");
        FirewallRule allow = new FirewallRule("Web", 8080, 8080, "TCP", "ALLOW", true);
        runner.when(LinuxFirewall.ufwAddCommand(allow), 0, "Rule added\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        assertEquals(FirewallStatus.READY, firewall.status());
        firewall.add(allow);
        assertEquals(List.of(LinuxFirewall.ufwStatusCommand(), LinuxFirewall.ufwAddCommand(allow)), runner.commands);
        assertEquals(List.of("ufw", "allow", "8080/tcp"), runner.commands.get(1));
        assertFalse(runner.commands.stream().flatMap(List::stream).anyMatch(part -> part.contains("bash")));
    }

    @Test
    void cancelledDetectionIsNotTreatedAsAMissingFirewall() {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), () -> {
            throw new PrivilegeRunner.CancelledException("Request dismissed");
        });
        LinuxFirewall firewall = new LinuxFirewall(runner);
        IOException error = assertThrows(IOException.class, () -> firewall.add(
                new FirewallRule("Web", 8080, 8080, "TCP", "ALLOW", true)));
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
        assertEquals(List.of(LinuxFirewall.ufwStatusCommand()), runner.commands);
    }

    @Test
    void firewalldWritesArePermanentThenReload() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        FirewallRule allow = new FirewallRule("Web", 8080, 8080, "TCP", "ALLOW", true);
        FirewallRule block = new FirewallRule("Drop", 5353, 5353, "UDP", "BLOCK", true);
        runner.when(LinuxFirewall.firewalldAddAllowCommand(allow), 0, "success\n");
        runner.when(LinuxFirewall.firewalldAddBlockCommand(block), 0, "success\n");
        runner.when(LinuxFirewall.firewalldReloadCommand(), 0, "success\n");
        runner.when(LinuxFirewall.firewalldRemoveAllowCommand(allow), 0, "success\n");
        runner.when(LinuxFirewall.firewalldRemoveBlockCommand(block), 0, "success\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        firewall.add(allow);
        firewall.add(block);
        firewall.remove(allow);
        firewall.remove(block);
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldAddAllowCommand(allow)));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldAddBlockCommand(block)));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldRemoveAllowCommand(allow)));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldRemoveBlockCommand(block)));
        long reloads = runner.commands.stream().filter(LinuxFirewall.firewalldReloadCommand()::equals).count();
        assertEquals(4, reloads);
        assertFalse(runner.liveProcessStarted);
    }

    @Test
    void firewalldRunningButListAuthorizationFailedIsNeedsAdmin() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        runner.when(LinuxFirewall.firewalldListPortsCommand(), 1, "Authorization failed.\n");
        runner.when(LinuxFirewall.firewalldListRichRulesCommand(), 1, "Authorization failed.\n");
        LinuxFirewall firewall = new LinuxFirewall(runner);
        assertEquals(FirewallStatus.NEEDS_ADMIN, firewall.status());
        assertFalse(runner.liveProcessStarted);
    }

    @Test
    void firewalldRichRulesAuthorizationFailedIsNeedsAdmin() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        runner.when(LinuxFirewall.firewalldListPortsCommand(), 0, FIREWALLD_PORTS);
        runner.when(LinuxFirewall.firewalldListRichRulesCommand(), 1, "Authorization failed.\n");
        assertEquals(FirewallStatus.NEEDS_ADMIN, new LinuxFirewall(runner).status());
    }

    @Test
    void cancelledStatusReadIsNotTreatedAsNeedsAdminOrMissing() {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), () -> {
            throw new PrivilegeRunner.CancelledException("Request dismissed");
        });
        LinuxFirewall firewall = new LinuxFirewall(runner);
        IOException error = assertThrows(IOException.class, firewall::status);
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
    }

    @Test
    void firewalldReloadCancelAfterPermanentWriteStillThrows() throws Exception {
        RecordingRunner runner = new RecordingRunner();
        runner.when(LinuxFirewall.ufwStatusCommand(), 0, "Status: inactive\n");
        runner.when(LinuxFirewall.firewalldStateCommand(), 0, "running\n");
        runner.when(LinuxFirewall.firewalldListPortsCommand(), 0, "");
        runner.when(LinuxFirewall.firewalldListRichRulesCommand(), 0, "");
        FirewallRule allow = new FirewallRule("Web", 8080, 8080, "TCP", "ALLOW", true);
        runner.when(LinuxFirewall.firewalldAddAllowCommand(allow), 0, "success\n");
        runner.when(LinuxFirewall.firewalldReloadCommand(), () -> {
            throw new PrivilegeRunner.CancelledException("Request dismissed");
        });
        LinuxFirewall firewall = new LinuxFirewall(runner);
        IOException error = assertThrows(IOException.class, () -> firewall.add(allow));
        assertTrue(error instanceof PrivilegeRunner.CancelledException);
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldAddAllowCommand(allow)));
        assertTrue(runner.commands.contains(LinuxFirewall.firewalldReloadCommand()));
    }

    private static final class RecordingRunner implements LinuxFirewall.Runner {
        private final List<List<String>> commands = new ArrayList<>();
        private final List<Expectation> expectations = new ArrayList<>();
        private boolean liveProcessStarted;

        private void when(List<String> command, int exitCode, String output) {
            when(command, () -> new LinuxFirewall.CommandResult(exitCode, output));
        }

        private void when(List<String> command, Reply reply) {
            expectations.add(new Expectation(List.copyOf(command), List.of(reply), new int[] {0}));
        }

        private void whenSequence(List<String> command, LinuxFirewall.CommandResult... results) {
            List<Reply> replies = new ArrayList<>();
            for (LinuxFirewall.CommandResult result : results) {
                replies.add(() -> result);
            }
            expectations.add(new Expectation(List.copyOf(command), List.copyOf(replies), new int[] {0}));
        }

        @Override
        public LinuxFirewall.CommandResult run(List<String> command) throws IOException {
            commands.add(List.copyOf(command));
            for (Expectation expectation : expectations) {
                if (expectation.command.equals(command)) {
                    int index = Math.min(expectation.cursor[0], expectation.replies.size() - 1);
                    expectation.cursor[0]++;
                    return expectation.replies.get(index).get();
                }
            }
            return new LinuxFirewall.CommandResult(0, "");
        }

        @FunctionalInterface
        private interface Reply {
            LinuxFirewall.CommandResult get() throws IOException;
        }

        private record Expectation(List<String> command, List<Reply> replies, int[] cursor) {
        }
    }
}
