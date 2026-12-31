package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LinuxFirewall implements FirewallBackend {
    private static final Pattern UFW_NUMBERED = Pattern.compile(
            "^\\[\\s*(\\d+)\\]\\s+(\\S+)(.*)$");
    private static final Pattern PORT_TOKEN = Pattern.compile(
            "^(\\d+)(?::(\\d+))?(?:-(\\d+))?/(tcp|udp)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RICH_PORT = Pattern.compile("port=\"([^\"]+)\"");
    private static final Pattern RICH_PROTOCOL = Pattern.compile("protocol=\"([^\"]+)\"");

    record CommandResult(int exitCode, String output) {
        CommandResult {
            output = output == null ? "" : output;
        }
    }

    @FunctionalInterface
    interface Runner {
        CommandResult run(List<String> command) throws IOException;
    }

    private enum Tool {
        UFW,
        FIREWALLD,
        NONE,
        NEEDS_ADMIN
    }

    private final Runner runner;
    private String permissionOutput = "";
    private Tool cachedTool;

    LinuxFirewall() {
        this(LinuxFirewall::runLive);
    }

    LinuxFirewall(Runner runner) {
        this.runner = Objects.requireNonNull(runner);
    }

    static List<String> ufwStatusCommand() {
        return List.of("ufw", "status");
    }

    static List<String> ufwListCommand() {
        return List.of("ufw", "status", "numbered");
    }

    static List<String> firewalldStateCommand() {
        return List.of("firewall-cmd", "--state");
    }

    static List<String> firewalldListPortsCommand() {
        return List.of("firewall-cmd", "--list-ports");
    }

    static List<String> firewalldListRichRulesCommand() {
        return List.of("firewall-cmd", "--list-rich-rules");
    }

    static List<String> firewalldReloadCommand() {
        return List.of("firewall-cmd", "--reload");
    }

    static List<String> ufwAddCommand(FirewallRule rule) {
        String verb = "BLOCK".equals(rule.action()) ? "deny" : "allow";
        return List.of("ufw", verb, ufwPortToken(rule));
    }

    static List<String> ufwDeleteCommand(int number) {
        return List.of("ufw", "--force", "delete", Integer.toString(number));
    }

    static List<String> firewalldAddAllowCommand(FirewallRule rule) {
        return List.of("firewall-cmd", "--permanent", "--add-port=" + firewalldPortToken(rule));
    }

    static List<String> firewalldRemoveAllowCommand(FirewallRule rule) {
        return List.of("firewall-cmd", "--permanent", "--remove-port=" + firewalldPortToken(rule));
    }

    static List<String> firewalldAddBlockCommand(FirewallRule rule) {
        return List.of("firewall-cmd", "--permanent", "--add-rich-rule=" + firewalldDropRule(rule));
    }

    static List<String> firewalldRemoveBlockCommand(FirewallRule rule) {
        return List.of("firewall-cmd", "--permanent", "--remove-rich-rule=" + firewalldDropRule(rule));
    }

    static List<FirewallRule> parseUfw(String output) {
        List<FirewallRule> rules = new ArrayList<>();
        for (NumberedUfwRule numbered : parseUfwNumbered(output)) {
            rules.add(numbered.rule());
        }
        return List.copyOf(rules);
    }

    static List<FirewallRule> parseFirewalldPorts(String output) {
        List<FirewallRule> rules = new ArrayList<>();
        if (output == null || output.isBlank()) {
            return List.of();
        }
        for (String rawLine : output.split("\\R", -1)) {
            for (String token : rawLine.trim().split("\\s+")) {
                if (token.isEmpty()) {
                    continue;
                }
                FirewallRule rule = ruleFromPortToken(token, "ALLOW");
                if (rule != null) {
                    rules.add(rule);
                }
            }
        }
        return List.copyOf(rules);
    }

    static List<FirewallRule> parseFirewalldRichRules(String output) {
        List<FirewallRule> rules = new ArrayList<>();
        if (output == null || output.isBlank()) {
            return List.of();
        }
        for (String rawLine : output.split("\\R", -1)) {
            FirewallRule rule = parseRichRule(rawLine.trim());
            if (rule != null) {
                rules.add(rule);
            }
        }
        return List.copyOf(rules);
    }

    @Override
    public FirewallStatus status() throws IOException {
        try {
            Tool tool = detect();
            if (tool == Tool.NEEDS_ADMIN) {
                return FirewallStatus.NEEDS_ADMIN;
            }
            if (tool == Tool.NONE) {
                return FirewallStatus.MISSING;
            }
            if (tool == Tool.FIREWALLD && firewalldListingNeedsAdmin()) {
                return FirewallStatus.NEEDS_ADMIN;
            }
            return FirewallStatus.READY;
        } catch (PrivilegeRunner.CancelledException ex) {
            throw ex;
        } catch (IOException ex) {
            return FirewallStatus.MISSING;
        }
    }

    @Override
    public List<FirewallRule> listInbound() throws IOException {
        Tool tool = requireTool();
        if (tool == Tool.UFW) {
            CommandResult listed = runner.run(ufwListCommand());
            requireReadable(listed, "ufw list failed");
            return parseUfw(listed.output());
        }
        CommandResult ports = runner.run(firewalldListPortsCommand());
        requireReadable(ports, "firewall-cmd list-ports failed");
        CommandResult rich = runner.run(firewalldListRichRulesCommand());
        requireReadable(rich, "firewall-cmd list-rich-rules failed");
        List<FirewallRule> rules = new ArrayList<>();
        rules.addAll(parseFirewalldPorts(ports.output()));
        rules.addAll(parseFirewalldRichRules(rich.output()));
        return List.copyOf(rules);
    }

    @Override
    public void add(FirewallRule rule) throws IOException {
        Tool tool = requireTool();
        if (tool == Tool.UFW) {
            runWrite(ufwAddCommand(rule), "ufw add failed");
            return;
        }
        if ("BLOCK".equals(rule.action())) {
            runWrite(firewalldAddBlockCommand(rule), "firewall-cmd add rich rule failed");
        } else {
            runWrite(firewalldAddAllowCommand(rule), "firewall-cmd add-port failed");
        }
        runWrite(firewalldReloadCommand(), "firewall-cmd reload failed");
    }

    @Override
    public void remove(FirewallRule rule) throws IOException {
        Tool tool = requireTool();
        if (tool == Tool.UFW) {
            CommandResult listed = runner.run(ufwListCommand());
            requireReadable(listed, "ufw list failed");
            Integer number = currentUfwNumber(listed.output(), rule);
            if (number == null) {
                throw new IOException("ufw rule number was not found");
            }
            runWrite(ufwDeleteCommand(number), "ufw delete failed");
            return;
        }
        if ("BLOCK".equals(rule.action())) {
            runWrite(firewalldRemoveBlockCommand(rule), "firewall-cmd remove rich rule failed");
        } else {
            runWrite(firewalldRemoveAllowCommand(rule), "firewall-cmd remove-port failed");
        }
        runWrite(firewalldReloadCommand(), "firewall-cmd reload failed");
    }

    void rememberDetectedTool(LinuxFirewall other) {
        if (other != null && (other.cachedTool == Tool.UFW || other.cachedTool == Tool.FIREWALLD)) {
            cachedTool = other.cachedTool;
        }
    }

    private Tool detect() throws IOException {
        if (cachedTool == Tool.UFW || cachedTool == Tool.FIREWALLD) {
            return cachedTool;
        }
        permissionOutput = "";
        try {
            CommandResult ufw = runner.run(ufwStatusCommand());
            if (needsAdmin(ufw.output())) {
                permissionOutput = ufw.output();
                return Tool.NEEDS_ADMIN;
            }
            if (isUfwActive(ufw.output())) {
                cachedTool = Tool.UFW;
                return cachedTool;
            }
        } catch (PrivilegeRunner.CancelledException ex) {
            throw ex;
        } catch (IOException ex) {
            // ufw is missing; fall through to firewalld
        }
        try {
            CommandResult firewalld = runner.run(firewalldStateCommand());
            if (needsAdmin(firewalld.output())) {
                permissionOutput = firewalld.output();
                return Tool.NEEDS_ADMIN;
            }
            if (isFirewalldRunning(firewalld.output())) {
                cachedTool = Tool.FIREWALLD;
                return cachedTool;
            }
        } catch (PrivilegeRunner.CancelledException ex) {
            throw ex;
        } catch (IOException ex) {
            // firewalld is missing
        }
        return Tool.NONE;
    }

    private boolean firewalldListingNeedsAdmin() throws IOException {
        try {
            CommandResult ports = runner.run(firewalldListPortsCommand());
            if (needsAdmin(ports.output())) {
                permissionOutput = ports.output();
                return true;
            }
            CommandResult rich = runner.run(firewalldListRichRulesCommand());
            if (needsAdmin(rich.output())) {
                permissionOutput = rich.output();
                return true;
            }
            return false;
        } catch (PrivilegeRunner.CancelledException ex) {
            throw ex;
        } catch (IOException ex) {
            return false;
        }
    }

    private Tool requireTool() throws IOException {
        Tool tool = detect();
        if (tool == Tool.NEEDS_ADMIN) {
            throw new IOException(permissionOutput.isBlank()
                    ? "firewall read requires administrator permission"
                    : permissionOutput);
        }
        if (tool == Tool.NONE) {
            throw new IOException("no compatible Linux firewall is available");
        }
        return tool;
    }

    private void runWrite(List<String> command, String fallback) throws IOException {
        CommandResult result = runner.run(command);
        if (needsAdmin(result.output())) {
            throw new IOException(result.output());
        }
        if (result.exitCode() != 0) {
            throw new IOException(result.output().isBlank() ? fallback : result.output());
        }
    }

    private static void requireReadable(CommandResult result, String fallback) throws IOException {
        if (needsAdmin(result.output())) {
            throw new IOException(result.output());
        }
        if (result.exitCode() != 0) {
            throw new IOException(result.output().isBlank() ? fallback : result.output());
        }
    }

    private static boolean isUfwActive(String output) {
        return output != null && output.stripLeading().startsWith("Status: active");
    }

    private static boolean isFirewalldRunning(String output) {
        if (output == null) {
            return false;
        }
        for (String rawLine : output.split("\\R")) {
            if (rawLine.trim().equals("running")) {
                return true;
            }
        }
        return output.trim().equals("running");
    }

    private static boolean needsAdmin(String output) {
        if (output == null) {
            return false;
        }
        String text = output.toLowerCase(Locale.ROOT);
        return text.contains("permission denied")
                || text.contains("you need to be root")
                || text.contains("must be root")
                || text.contains("authorization failed")
                || text.contains("operation not permitted");
    }

    private static List<NumberedUfwRule> parseUfwNumbered(String output) {
        List<NumberedUfwRule> rules = new ArrayList<>();
        if (output == null || output.isBlank()) {
            return List.of();
        }
        for (String rawLine : output.split("\\R", -1)) {
            NumberedUfwRule numbered = parseUfwLine(rawLine.trim());
            if (numbered != null) {
                rules.add(numbered);
            }
        }
        return rules;
    }

    private static NumberedUfwRule parseUfwLine(String line) {
        Matcher matcher = UFW_NUMBERED.matcher(line);
        if (!matcher.matches()) {
            return null;
        }
        String rest = matcher.group(3);
        if (rest.contains("(v6)") || line.contains("(v6)")) {
            return null;
        }
        String token = matcher.group(2);
        String action = ufwAction(rest);
        if (action == null) {
            return null;
        }
        FirewallRule rule = ruleFromPortToken(token, action);
        if (rule == null) {
            return null;
        }
        return new NumberedUfwRule(Integer.parseInt(matcher.group(1)), rule);
    }

    private static String ufwAction(String rest) {
        String text = rest.toUpperCase(Locale.ROOT);
        if (text.contains("ALLOW IN")) {
            return "ALLOW";
        }
        if (text.contains("DENY IN")) {
            return "BLOCK";
        }
        return null;
    }

    private static Integer currentUfwNumber(String output, FirewallRule target) {
        for (NumberedUfwRule numbered : parseUfwNumbered(output)) {
            if (samePortRule(numbered.rule(), target)) {
                return numbered.number();
            }
        }
        return null;
    }

    private static boolean samePortRule(FirewallRule existing, FirewallRule target) {
        return existing.portFrom() == target.portFrom()
                && existing.portTo() == target.portTo()
                && existing.protocol().equalsIgnoreCase(target.protocol())
                && existing.action().equals(target.action());
    }

    private static FirewallRule parseRichRule(String line) {
        if (line.isEmpty() || !line.startsWith("rule ")) {
            return null;
        }
        if (!line.contains(" port ")) {
            return null;
        }
        Matcher portMatcher = RICH_PORT.matcher(line);
        Matcher protocolMatcher = RICH_PROTOCOL.matcher(line);
        if (!portMatcher.find() || !protocolMatcher.find()) {
            return null;
        }
        String action = richAction(line);
        if (action == null) {
            return null;
        }
        String protocol = protocolMatcher.group(1).toUpperCase(Locale.ROOT);
        if (!"TCP".equals(protocol) && !"UDP".equals(protocol)) {
            return null;
        }
        int[] ports = parsePortBounds(portMatcher.group(1));
        if (ports == null) {
            return null;
        }
        return new FirewallRule(
                displayedName(ports[0], ports[1], protocol, true),
                ports[0],
                ports[1],
                protocol,
                action,
                true);
    }

    private static String richAction(String line) {
        String text = line.toLowerCase(Locale.ROOT);
        if (text.endsWith(" drop") || text.endsWith(" reject") || text.contains(" drop ") || text.contains(" reject ")) {
            return "BLOCK";
        }
        if (text.endsWith(" accept") || text.contains(" accept ")) {
            return "ALLOW";
        }
        return null;
    }

    private static FirewallRule ruleFromPortToken(String token, String action) {
        Matcher matcher = PORT_TOKEN.matcher(token);
        if (!matcher.matches()) {
            return null;
        }
        int from = Integer.parseInt(matcher.group(1));
        Integer colonTo = matcher.group(2) == null ? null : Integer.parseInt(matcher.group(2));
        Integer dashTo = matcher.group(3) == null ? null : Integer.parseInt(matcher.group(3));
        int to = colonTo != null ? colonTo : dashTo != null ? dashTo : from;
        String protocol = matcher.group(4).toUpperCase(Locale.ROOT);
        boolean firewalldStyle = dashTo != null;
        return new FirewallRule(displayedName(from, to, protocol, firewalldStyle), from, to, protocol, action, true);
    }

    private static int[] parsePortBounds(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String ports = value.trim();
        int slash = ports.indexOf('/');
        if (slash >= 0) {
            ports = ports.substring(0, slash);
        }
        int dash = ports.indexOf('-');
        try {
            if (dash < 0) {
                int port = Integer.parseInt(ports);
                return new int[] {port, port};
            }
            int from = Integer.parseInt(ports.substring(0, dash).trim());
            int to = Integer.parseInt(ports.substring(dash + 1).trim());
            return new int[] {from, to};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String displayedName(int portFrom, int portTo, String protocol, boolean firewalldStyle) {
        String proto = protocol.toLowerCase(Locale.ROOT);
        if (portFrom == portTo) {
            return portFrom + "/" + proto;
        }
        String separator = firewalldStyle ? "-" : ":";
        return portFrom + separator + portTo + "/" + proto;
    }

    private static String ufwPortToken(FirewallRule rule) {
        String proto = rule.protocol().toLowerCase(Locale.ROOT);
        if (rule.portFrom() == rule.portTo()) {
            return rule.portFrom() + "/" + proto;
        }
        return rule.portFrom() + ":" + rule.portTo() + "/" + proto;
    }

    private static String firewalldPortToken(FirewallRule rule) {
        String proto = rule.protocol().toLowerCase(Locale.ROOT);
        if (rule.portFrom() == rule.portTo()) {
            return rule.portFrom() + "/" + proto;
        }
        return rule.portFrom() + "-" + rule.portTo() + "/" + proto;
    }

    private static String firewalldDropRule(FirewallRule rule) {
        String port = rule.portFrom() == rule.portTo()
                ? Integer.toString(rule.portFrom())
                : rule.portFrom() + "-" + rule.portTo();
        String protocol = rule.protocol().toLowerCase(Locale.ROOT);
        return "rule port port=\"" + port + "\" protocol=\"" + protocol + "\" drop";
    }

    private static CommandResult runLive(List<String> command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            int exitCode = process.waitFor();
            return new CommandResult(exitCode, output);
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running firewall command", ex);
        }
    }

    private record NumberedUfwRule(int number, FirewallRule rule) {
    }
}
