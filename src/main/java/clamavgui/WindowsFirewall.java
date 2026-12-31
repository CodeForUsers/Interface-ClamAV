package clamavgui;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class WindowsFirewall implements FirewallBackend {
    record CommandResult(int exitCode, String output) {
        CommandResult {
            output = output == null ? "" : output;
        }
    }

    @FunctionalInterface
    interface Runner {
        CommandResult run(List<String> command) throws IOException;
    }

    private final Runner runner;

    WindowsFirewall() {
        this(WindowsFirewall::runLive);
    }

    WindowsFirewall(Runner runner) {
        this.runner = Objects.requireNonNull(runner);
    }

    static List<String> readCommand() {
        return List.of("netsh", "advfirewall", "firewall", "show", "rule", "name=all", "dir=in");
    }

    static List<String> statusCommand() {
        return List.of("netsh", "advfirewall", "show", "currentprofile");
    }

    static List<String> addCommand(FirewallRule rule) {
        String localPort = rule.portFrom() == rule.portTo()
                ? "localport=" + rule.portFrom()
                : "localport=" + rule.portFrom() + "-" + rule.portTo();
        String action = "BLOCK".equals(rule.action()) ? "action=block" : "action=allow";
        return List.of(
                "netsh",
                "advfirewall",
                "firewall",
                "add",
                "rule",
                "name=" + rule.name(),
                "dir=in",
                action,
                "protocol=" + rule.protocol(),
                localPort);
    }

    static List<String> deleteCommand(FirewallRule rule) {
        String localPort = rule.portFrom() == rule.portTo()
                ? "localport=" + rule.portFrom()
                : "localport=" + rule.portFrom() + "-" + rule.portTo();
        return List.of(
                "netsh",
                "advfirewall",
                "firewall",
                "delete",
                "rule",
                "name=" + rule.name(),
                "dir=in",
                "protocol=" + rule.protocol(),
                localPort);
    }

    static List<FirewallRule> parse(String output) {
        List<FirewallRule> rules = new ArrayList<>();
        if (output == null || output.isBlank()) {
            return List.of();
        }
        String name = null;
        String direction = null;
        String protocol = null;
        String localPort = null;
        String action = null;
        for (String rawLine : output.split("\\R", -1)) {
            String line = rawLine.trim();
            if (line.isEmpty() || isSeparator(line)) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String label = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            if (isNameLabel(label)) {
                addParsed(rules, name, direction, protocol, localPort, action);
                name = value;
                direction = null;
                protocol = null;
                localPort = null;
                action = null;
            } else if (isDirectionLabel(label)) {
                direction = value;
            } else if (isProtocolLabel(label)) {
                protocol = value;
            } else if (isLocalPortLabel(label)) {
                localPort = value;
            } else if (isActionLabel(label)) {
                action = value;
            }
        }
        addParsed(rules, name, direction, protocol, localPort, action);
        return List.copyOf(rules);
    }

    @Override
    public FirewallStatus status() throws IOException {
        try {
            CommandResult result = runner.run(statusCommand());
            return statusFrom(result);
        } catch (PrivilegeRunner.CancelledException ex) {
            throw ex;
        } catch (IOException ex) {
            return FirewallStatus.MISSING;
        }
    }

    @Override
    public List<FirewallRule> listInbound() throws IOException {
        CommandResult result = runner.run(readCommand());
        if (needsAdmin(result.output())) {
            throw new IOException(result.output());
        }
        if (result.exitCode() != 0) {
            throw new IOException(result.output().isBlank() ? "netsh list failed" : result.output());
        }
        return parse(result.output());
    }

    @Override
    public void add(FirewallRule rule) throws IOException {
        runWrite(addCommand(rule));
    }

    @Override
    public void remove(FirewallRule rule) throws IOException {
        runWrite(deleteCommand(rule));
    }

    private void runWrite(List<String> command) throws IOException {
        CommandResult result = runner.run(command);
        if (result.exitCode() != 0) {
            throw new IOException(result.output().isBlank() ? "netsh write failed" : result.output());
        }
    }

    private static FirewallStatus statusFrom(CommandResult result) {
        String output = result.output();
        if (needsAdmin(output)) {
            return FirewallStatus.NEEDS_ADMIN;
        }
        if (result.exitCode() != 0 || output.isBlank()) {
            return FirewallStatus.MISSING;
        }
        if (isDisabled(output)) {
            return FirewallStatus.DISABLED;
        }
        return FirewallStatus.READY;
    }

    private static boolean needsAdmin(String output) {
        String text = output.toLowerCase(Locale.ROOT);
        return text.contains("requires elevation")
                || text.contains("access is denied")
                || text.contains("acceso denegado")
                || text.contains("requested operation requires elevation");
    }

    private static boolean isDisabled(String output) {
        for (String rawLine : output.split("\\R")) {
            String line = rawLine.trim();
            int colon = indexOfStateSeparator(line);
            if (colon < 0) {
                continue;
            }
            String label = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            if (label.equalsIgnoreCase("State") || label.equalsIgnoreCase("Estado")) {
                return isDisabledState(value);
            }
        }
        return false;
    }

    private static int indexOfStateSeparator(String line) {
        int colon = line.indexOf(':');
        if (colon >= 0) {
            return colon;
        }
        if (line.regionMatches(true, 0, "State", 0, 5) || line.regionMatches(true, 0, "Estado", 0, 6)) {
            int space = line.indexOf(' ');
            return space;
        }
        return -1;
    }

    private static boolean isDisabledState(String value) {
        return value.equalsIgnoreCase("OFF")
                || value.equalsIgnoreCase("DESACTIVAR")
                || value.equalsIgnoreCase("DESACTIVADO")
                || value.equalsIgnoreCase("Desactivado");
    }

    static String decodeLiveOutput(byte[] bytes) {
        return decodeLiveOutput(bytes, liveOutputCharset());
    }

    static String decodeLiveOutput(byte[] bytes, Charset charset) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        return new String(bytes, charset);
    }

    static Charset liveOutputCharset() {
        if (isWindows()) {
            return oemCharset();
        }
        return StandardCharsets.UTF_8;
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }

    private static Charset oemCharset() {
        Charset detected = firstCharset(
                System.getProperty("stdout.encoding"),
                System.getProperty("sun.stdout.encoding"),
                System.getProperty("stderr.encoding"),
                System.getProperty("sun.stderr.encoding"));
        if (detected != null && isOemCharset(detected)) {
            return detected;
        }
        Charset cp850 = charsetNamed("IBM850");
        if (cp850 != null) {
            return cp850;
        }
        Charset cp437 = charsetNamed("IBM437");
        if (cp437 != null) {
            return cp437;
        }
        return Charset.defaultCharset();
    }

    private static boolean isOemCharset(Charset charset) {
        String name = charset.name().toUpperCase(Locale.ROOT);
        return name.startsWith("IBM") || name.startsWith("CP") || name.contains("OEM");
    }

    private static Charset firstCharset(String... names) {
        for (String name : names) {
            Charset charset = charsetNamed(name);
            if (charset != null) {
                return charset;
            }
        }
        return null;
    }

    private static Charset charsetNamed(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Charset.forName(name.trim());
        } catch (IllegalCharsetNameException | UnsupportedCharsetException ex) {
            return null;
        }
    }

    private static void addParsed(
            List<FirewallRule> rules,
            String name,
            String direction,
            String protocol,
            String localPort,
            String action) {
        if (name == null || name.isBlank()) {
            return;
        }
        if (!isInbound(direction)) {
            return;
        }
        if (localPort == null || isIgnoredPort(localPort)) {
            return;
        }
        String proto = normalizeProtocol(protocol);
        if (proto == null) {
            return;
        }
        String mappedAction = mapAction(action);
        if (mappedAction == null) {
            return;
        }
        int[] ports = parsePorts(localPort);
        if (ports == null) {
            return;
        }
        rules.add(new FirewallRule(name, ports[0], ports[1], proto, mappedAction, true));
    }

    private static boolean isInbound(String direction) {
        if (direction == null) {
            return false;
        }
        String value = direction.trim();
        return value.equalsIgnoreCase("In") || value.equalsIgnoreCase("Entrada");
    }

    private static boolean isIgnoredPort(String localPort) {
        String value = localPort.trim();
        return value.equalsIgnoreCase("Any")
                || value.equalsIgnoreCase("RPC")
                || value.equalsIgnoreCase("Cualquiera");
    }

    private static String normalizeProtocol(String protocol) {
        if (protocol == null) {
            return null;
        }
        String value = protocol.trim().toUpperCase(Locale.ROOT);
        if ("TCP".equals(value) || "UDP".equals(value)) {
            return value;
        }
        return null;
    }

    private static String mapAction(String action) {
        if (action == null) {
            return null;
        }
        String value = action.trim();
        if (value.equalsIgnoreCase("Allow") || value.equalsIgnoreCase("Permitir")) {
            return "ALLOW";
        }
        if (value.equalsIgnoreCase("Block") || value.equalsIgnoreCase("Bloquear")) {
            return "BLOCK";
        }
        return null;
    }

    private static int[] parsePorts(String localPort) {
        String value = localPort.trim();
        int dash = value.indexOf('-');
        try {
            if (dash < 0) {
                int port = Integer.parseInt(value);
                return new int[] {port, port};
            }
            int from = Integer.parseInt(value.substring(0, dash).trim());
            int to = Integer.parseInt(value.substring(dash + 1).trim());
            return new int[] {from, to};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean isNameLabel(String label) {
        return label.equalsIgnoreCase("Rule Name") || label.equalsIgnoreCase("Nombre de regla");
    }

    private static boolean isDirectionLabel(String label) {
        return label.equalsIgnoreCase("Direction") || label.equalsIgnoreCase("Dirección");
    }

    private static boolean isProtocolLabel(String label) {
        return label.equalsIgnoreCase("Protocol") || label.equalsIgnoreCase("Protocolo");
    }

    private static boolean isLocalPortLabel(String label) {
        return label.equalsIgnoreCase("LocalPort") || label.equalsIgnoreCase("Puerto local");
    }

    private static boolean isActionLabel(String label) {
        return label.equalsIgnoreCase("Action") || label.equalsIgnoreCase("Acción");
    }

    private static boolean isSeparator(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) != '-') {
                return false;
            }
        }
        return !line.isEmpty();
    }

    private static CommandResult runLive(List<String> command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = decodeLiveOutput(process.getInputStream().readAllBytes());
        try {
            int exitCode = process.waitFor();
            return new CommandResult(exitCode, output);
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running firewall command", ex);
        }
    }
}
