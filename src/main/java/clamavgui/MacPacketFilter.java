package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class MacPacketFilter implements FirewallBackend {
    static final String ANCHOR_NAME = "com.codeforusers.clamavgui";
    private static final String ANCHOR_LINE = "anchor \"" + ANCHOR_NAME + "\"";

    record CommandResult(int exitCode, String output) {
        CommandResult {
            output = output == null ? "" : output;
        }
    }

    record ActivationPlan(
            boolean refused,
            String anchorFileContents,
            String mainRulesFileContents,
            List<List<String>> commands) {
        ActivationPlan {
            anchorFileContents = anchorFileContents == null ? "" : anchorFileContents;
            mainRulesFileContents = mainRulesFileContents == null ? "" : mainRulesFileContents;
            commands = commands == null ? List.of() : List.copyOf(commands);
        }

        static ActivationPlan refuse() {
            return new ActivationPlan(true, "", "", List.of());
        }
    }

    @FunctionalInterface
    interface Runner {
        CommandResult run(List<String> command) throws IOException;
    }

    private final Runner runner;
    private final Path anchorFile;
    private final Path mainRulesFile;

    MacPacketFilter() {
        this(
                MacPacketFilter::runLive,
                AppPaths.pfAnchorFile(),
                AppPaths.dataDir().resolve("clamav-gui-pf-main.conf"));
    }

    MacPacketFilter(Runner runner, Path anchorFile, Path mainRulesFile) {
        this.runner = Objects.requireNonNull(runner);
        this.anchorFile = Objects.requireNonNull(anchorFile);
        this.mainRulesFile = Objects.requireNonNull(mainRulesFile);
    }

    static List<String> statusCommand() {
        return List.of("pfctl", "-s", "info");
    }

    static List<String> anchorRulesCommand() {
        return List.of("pfctl", "-a", ANCHOR_NAME, "-sr");
    }

    static List<String> mainRulesCommand() {
        return List.of("pfctl", "-sr");
    }

    static List<String> translationRulesCommand() {
        return List.of("pfctl", "-s", "nat");
    }

    static List<String> queueRulesCommand() {
        return List.of("pfctl", "-s", "queue");
    }

    static List<String> loadMainCommand(Path file) {
        return List.of("pfctl", "-f", file.toString());
    }

    static List<String> loadAnchorCommand(Path file) {
        return List.of("pfctl", "-a", ANCHOR_NAME, "-f", file.toString());
    }

    static List<FirewallRule> parse(String output, boolean fromAppAnchor) {
        List<FirewallRule> rules = new ArrayList<>();
        if (output == null || output.isBlank()) {
            return List.of();
        }
        String pendingName = null;
        for (String rawLine : output.split("\\R", -1)) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("#")) {
                String comment = line.substring(1).trim();
                if (comment.regionMatches(true, 0, "name=", 0, 5)) {
                    pendingName = comment.substring(5).trim();
                }
                continue;
            }
            FirewallRule rule = parseRuleLine(line, fromAppAnchor, pendingName);
            pendingName = null;
            if (rule != null) {
                rules.add(rule);
            }
        }
        return List.copyOf(rules);
    }

    static String formatAnchor(List<FirewallRule> rules) {
        StringBuilder contents = new StringBuilder();
        if (rules == null) {
            return "";
        }
        for (FirewallRule rule : rules) {
            if (!isSafeRuleName(rule.name())) {
                throw new IllegalArgumentException("rule name contains control characters");
            }
            contents.append("# name=").append(rule.name()).append('\n');
            contents.append("BLOCK".equals(rule.action()) ? "block" : "pass");
            contents.append(" in proto ").append(rule.protocol().toLowerCase(Locale.ROOT));
            contents.append(" from any to any port ");
            if (rule.portFrom() == rule.portTo()) {
                contents.append(rule.portFrom());
            } else {
                contents.append(rule.portFrom()).append(':').append(rule.portTo());
            }
            contents.append('\n');
        }
        return contents.toString();
    }

    static ActivationPlan planActivation(
            String currentMainRulesDump, String anchorFileContents, Path anchorFile, Path mainRulesFile) {
        return planActivation(currentMainRulesDump, "", "", anchorFileContents, anchorFile, mainRulesFile);
    }

    static ActivationPlan planActivation(
            String filterDump,
            String translationDump,
            String queueDump,
            String anchorFileContents,
            Path anchorFile,
            Path mainRulesFile) {
        if (!canReadDump(filterDump) || !canReadDump(translationDump) || !canReadDump(queueDump)) {
            return ActivationPlan.refuse();
        }
        String preserved = preserveMainRules(filterDump, translationDump, queueDump);
        return new ActivationPlan(
                false,
                anchorFileContents == null ? "" : anchorFileContents,
                preserved,
                List.of(loadMainCommand(mainRulesFile), loadAnchorCommand(anchorFile)));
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
        CommandResult anchor = runner.run(anchorRulesCommand());
        requireReadable(anchor);
        CommandResult main = runner.run(mainRulesCommand());
        requireReadable(main);
        List<FirewallRule> rules = new ArrayList<>();
        rules.addAll(parse(anchor.output(), true));
        rules.addAll(parse(main.output(), false));
        return List.copyOf(rules);
    }

    @Override
    public void add(FirewallRule rule) throws IOException {
        if (rule != null && !isSafeRuleName(rule.name())) {
            throw new IOException("rule name contains control characters");
        }
        List<FirewallRule> current = new ArrayList<>(readAnchorRules());
        current.add(rule);
        applyAnchor(current);
    }

    @Override
    public void remove(FirewallRule rule) throws IOException {
        if (rule == null || !rule.removable()) {
            throw new IOException("rule is not in the application anchor");
        }
        if (!isSafeRuleName(rule.name())) {
            throw new IOException("rule name contains control characters");
        }
        List<FirewallRule> current = new ArrayList<>(readAnchorRules());
        boolean removed = current.removeIf(existing -> sameAnchorRule(existing, rule));
        if (!removed) {
            throw new IOException("rule is not in the application anchor");
        }
        applyAnchor(current);
    }

    private List<FirewallRule> readAnchorRules() throws IOException {
        CommandResult anchor = runner.run(anchorRulesCommand());
        requireReadable(anchor);
        return parse(anchor.output(), true);
    }

    private void applyAnchor(List<FirewallRule> appRules) throws IOException {
        for (FirewallRule rule : appRules) {
            if (rule == null || !isSafeRuleName(rule.name())) {
                throw new IOException("rule name contains control characters");
            }
        }
        CommandResult filter = runner.run(mainRulesCommand());
        CommandResult translation = runner.run(translationRulesCommand());
        CommandResult queues = runner.run(queueRulesCommand());
        requireReadable(filter);
        requireReadable(translation);
        requireReadable(queues);
        ActivationPlan plan = planActivation(
                filter.output(),
                translation.output(),
                queues.output(),
                formatAnchor(appRules),
                anchorFile,
                mainRulesFile);
        if (plan.refused()) {
            throw new IOException(unreadableDumpMessage(filter, translation, queues));
        }
        Path parent = anchorFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path mainParent = mainRulesFile.getParent();
        if (mainParent != null) {
            Files.createDirectories(mainParent);
        }
        boolean anchorExisted = Files.exists(anchorFile);
        boolean mainExisted = Files.exists(mainRulesFile);
        String previousAnchor = anchorExisted ? Files.readString(anchorFile, StandardCharsets.UTF_8) : null;
        String previousMain = mainExisted ? Files.readString(mainRulesFile, StandardCharsets.UTF_8) : null;
        Files.writeString(anchorFile, plan.anchorFileContents(), StandardCharsets.UTF_8);
        Files.writeString(mainRulesFile, plan.mainRulesFileContents(), StandardCharsets.UTF_8);
        boolean loaded = false;
        try {
            for (List<String> command : plan.commands()) {
                CommandResult result = runner.run(command);
                if (result.exitCode() != 0) {
                    if (!loaded) {
                        restoreAnchorFiles(anchorExisted, previousAnchor, mainExisted, previousMain);
                    }
                    throw new IOException(result.output().isBlank() ? "pfctl write failed" : result.output());
                }
                loaded = true;
            }
        } catch (IOException ex) {
            if (!loaded) {
                restoreAnchorFiles(anchorExisted, previousAnchor, mainExisted, previousMain);
            }
            throw ex;
        }
    }

    private void restoreAnchorFiles(
            boolean anchorExisted, String previousAnchor, boolean mainExisted, String previousMain)
            throws IOException {
        restoreFile(anchorFile, anchorExisted, previousAnchor);
        restoreFile(mainRulesFile, mainExisted, previousMain);
    }

    private static void restoreFile(Path file, boolean existed, String previous) throws IOException {
        if (existed) {
            Files.writeString(file, previous == null ? "" : previous, StandardCharsets.UTF_8);
            return;
        }
        Files.deleteIfExists(file);
    }

    private static void requireReadable(CommandResult result) throws IOException {
        if (needsAdmin(result.output())) {
            throw new IOException(result.output());
        }
        if (result.exitCode() != 0) {
            throw new IOException(result.output().isBlank() ? "pfctl read failed" : result.output());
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
        return output != null && output.toLowerCase(Locale.ROOT).contains("permission denied");
    }

    private static boolean isDisabled(String output) {
        for (String rawLine : output.split("\\R")) {
            if (rawLine.trim().equalsIgnoreCase("Status: Disabled")) {
                return true;
            }
        }
        return output.contains("Status: Disabled");
    }

    private static boolean sameAnchorRule(FirewallRule existing, FirewallRule target) {
        return existing.name().equals(target.name())
                && existing.portFrom() == target.portFrom()
                && existing.portTo() == target.portTo()
                && existing.protocol().equals(target.protocol())
                && existing.action().equals(target.action());
    }

    private static boolean canReadDump(String dump) {
        return dump != null && !needsAdmin(dump);
    }

    private static String preserveMainRules(String filterDump, String translationDump, String queueDump) {
        List<String> normalization = new ArrayList<>();
        List<String> queueing = new ArrayList<>();
        List<String> translation = new ArrayList<>();
        List<String> filtering = new ArrayList<>();
        collectRules(filterDump, filtering, normalization, queueing, translation, filtering);
        collectRules(queueDump, queueing, normalization, queueing, translation, filtering);
        collectRules(translationDump, translation, normalization, queueing, translation, filtering);
        StringBuilder preserved = new StringBuilder();
        appendSection(preserved, normalization);
        appendSection(preserved, queueing);
        appendSection(preserved, translation);
        appendSection(preserved, filtering);
        String assembled = preserved.toString();
        if (!containsAppAnchor(assembled)) {
            preserved.append(ANCHOR_LINE).append('\n');
        }
        return preserved.toString();
    }

    private static void collectRules(
            String dump,
            List<String> defaultBucket,
            List<String> normalization,
            List<String> queueing,
            List<String> translation,
            List<String> filtering) {
        if (dump == null || dump.isEmpty()) {
            return;
        }
        for (String rawLine : dump.split("\\R", -1)) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            switch (sectionOf(line)) {
                case NORMALIZATION -> normalization.add(line);
                case QUEUEING -> queueing.add(line);
                case TRANSLATION -> translation.add(line);
                case FILTERING -> filtering.add(line);
                case OTHER -> defaultBucket.add(line);
            }
        }
    }

    private static void appendSection(StringBuilder preserved, List<String> lines) {
        for (String line : lines) {
            preserved.append(line).append('\n');
        }
    }

    private enum RulesetSection {
        NORMALIZATION,
        QUEUEING,
        TRANSLATION,
        FILTERING,
        OTHER
    }

    private static RulesetSection sectionOf(String line) {
        String token = firstToken(line);
        if (token.startsWith("scrub") || ("no".equals(token) && secondToken(line).startsWith("scrub"))) {
            return RulesetSection.NORMALIZATION;
        }
        if (token.startsWith("dummynet")
                || token.startsWith("altq")
                || "queue".equals(token)
                || ("no".equals(token) && secondToken(line).startsWith("queue"))) {
            return RulesetSection.QUEUEING;
        }
        if (token.startsWith("nat")
                || token.startsWith("rdr")
                || token.startsWith("binat")
                || ("no".equals(token) && isTranslationToken(secondToken(line)))) {
            return RulesetSection.TRANSLATION;
        }
        if ("pass".equals(token)
                || "block".equals(token)
                || "match".equals(token)
                || "anchor".equals(token)
                || "antispoof".equals(token)
                || "load".equals(token)) {
            return RulesetSection.FILTERING;
        }
        return RulesetSection.OTHER;
    }

    private static boolean isTranslationToken(String token) {
        return token.startsWith("nat") || token.startsWith("rdr") || token.startsWith("binat");
    }

    private static String firstToken(String line) {
        int space = indexOfWhitespace(line);
        return space < 0 ? line.toLowerCase(Locale.ROOT) : line.substring(0, space).toLowerCase(Locale.ROOT);
    }

    private static String secondToken(String line) {
        int first = indexOfWhitespace(line);
        if (first < 0) {
            return "";
        }
        String rest = line.substring(first).trim();
        int space = indexOfWhitespace(rest);
        return space < 0 ? rest.toLowerCase(Locale.ROOT) : rest.substring(0, space).toLowerCase(Locale.ROOT);
    }

    private static int indexOfWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static boolean containsAppAnchor(String dump) {
        for (String rawLine : dump.split("\\R")) {
            String line = rawLine.trim();
            if (line.equals(ANCHOR_LINE) || line.startsWith(ANCHOR_LINE + " ")) {
                return true;
            }
        }
        return false;
    }

    static boolean isSafeRuleName(String name) {
        if (name == null) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (ch == '\n' || ch == '\r' || Character.isISOControl(ch)) {
                return false;
            }
        }
        return true;
    }

    private static String unreadableDumpMessage(CommandResult... dumps) {
        for (CommandResult dump : dumps) {
            if (dump.output() != null && !dump.output().isBlank()) {
                return dump.output();
            }
        }
        return "current pf rules dump is missing";
    }

    private static FirewallRule parseRuleLine(String line, boolean fromAppAnchor, String pendingName) {
        String[] tokens = line.split("\\s+");
        if (tokens.length == 0) {
            return null;
        }
        String actionToken = tokens[0].toLowerCase(Locale.ROOT);
        String action;
        if ("pass".equals(actionToken)) {
            action = "ALLOW";
        } else if ("block".equals(actionToken)) {
            action = "BLOCK";
        } else {
            return null;
        }
        boolean inbound = false;
        boolean outbound = false;
        String protocol = null;
        Integer portFrom = null;
        Integer portTo = null;
        for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            if ("in".equals(token)) {
                inbound = true;
            } else if ("out".equals(token)) {
                outbound = true;
            } else if ("proto".equals(token) && i + 1 < tokens.length) {
                protocol = tokens[++i].toUpperCase(Locale.ROOT);
            } else if ("port".equals(token) && i + 1 < tokens.length) {
                String portToken = tokens[++i];
                if ("=".equals(portToken) && i + 1 < tokens.length) {
                    portToken = tokens[++i];
                } else if (portToken.startsWith("=") && portToken.length() > 1) {
                    portToken = portToken.substring(1);
                }
                int[] ports = parsePortToken(portToken);
                if (ports != null) {
                    portFrom = ports[0];
                    portTo = ports[1];
                }
            }
        }
        if (outbound || !inbound) {
            return null;
        }
        if (!"TCP".equals(protocol) && !"UDP".equals(protocol)) {
            return null;
        }
        if (portFrom == null || portTo == null) {
            return null;
        }
        String name = pendingName != null && !pendingName.isBlank()
                ? pendingName
                : displayedName(portFrom, portTo, protocol);
        return new FirewallRule(name, portFrom, portTo, protocol, action, fromAppAnchor);
    }

    private static String displayedName(int portFrom, int portTo, String protocol) {
        String proto = protocol.toLowerCase(Locale.ROOT);
        if (portFrom == portTo) {
            return portFrom + "/" + proto;
        }
        return portFrom + ":" + portTo + "/" + proto;
    }

    private static int[] parsePortToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String value = token.trim();
        int colon = value.indexOf(':');
        try {
            if (colon < 0) {
                int port = Integer.parseInt(value);
                return new int[] {port, port};
            }
            int from = Integer.parseInt(value.substring(0, colon).trim());
            int to = Integer.parseInt(value.substring(colon + 1).trim());
            return new int[] {from, to};
        } catch (NumberFormatException ex) {
            return null;
        }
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
            throw new IOException("Interrupted while running packet filter command", ex);
        }
    }
}
