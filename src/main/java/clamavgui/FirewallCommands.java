package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class FirewallCommands {
    private FirewallCommands() {
    }

    static FirewallBackend forCurrentOs() {
        return forOs(System.getProperty("os.name", ""));
    }

    static FirewallBackend forOs(String osName) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return new ManagedFirewall(
                    new WindowsFirewall(FirewallCommands::runWindows),
                    new WindowsFirewall(FirewallCommands::runWindowsElevated));
        }
        if (os.contains("mac") || os.contains("darwin")) {
            Path anchor = AppPaths.pfAnchorFile();
            Path main = AppPaths.dataDir().resolve("clamav-gui-pf-main.conf");
            return new ManagedFirewall(
                    new MacPacketFilter(FirewallCommands::runMac, anchor, main),
                    new MacPacketFilter(FirewallCommands::runMacElevated, anchor, main));
        }
        return new ManagedFirewall(
                new LinuxFirewall(FirewallCommands::runLinux),
                new LinuxFirewall(FirewallCommands::runLinuxElevated));
    }

    static void retryReadsWithAdministrator(FirewallBackend backend) {
        if (backend instanceof ManagedFirewall managed) {
            managed.retryReadsWithAdministrator();
        }
    }

    private static WindowsFirewall.CommandResult runWindows(List<String> command) throws IOException {
        return windowsResult(runLive(command, WindowsFirewall.liveOutputCharset()));
    }

    private static WindowsFirewall.CommandResult runWindowsElevated(List<String> command) throws IOException {
        return windowsResult(elevatedResult(command));
    }

    private static MacPacketFilter.CommandResult runMac(List<String> command) throws IOException {
        return macResult(runLive(command, StandardCharsets.UTF_8));
    }

    private static MacPacketFilter.CommandResult runMacElevated(List<String> command) throws IOException {
        return macResult(elevatedResult(command));
    }

    private static LinuxFirewall.CommandResult runLinux(List<String> command) throws IOException {
        return linuxResult(runLive(command, StandardCharsets.UTF_8));
    }

    private static LinuxFirewall.CommandResult runLinuxElevated(List<String> command) throws IOException {
        return linuxResult(elevatedResult(command));
    }

    private static PrivilegeRunner.CommandResult elevatedResult(List<String> command) throws IOException {
        return PrivilegeRunner.runElevated(command);
    }

    private static PrivilegeRunner.CommandResult runLive(List<String> command, java.nio.charset.Charset charset)
            throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), charset);
        try {
            int exitCode = process.waitFor();
            return new PrivilegeRunner.CommandResult(exitCode, output);
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running firewall command", ex);
        }
    }

    private static WindowsFirewall.CommandResult windowsResult(PrivilegeRunner.CommandResult result) {
        return new WindowsFirewall.CommandResult(result.exitCode(), result.output());
    }

    private static MacPacketFilter.CommandResult macResult(PrivilegeRunner.CommandResult result) {
        return new MacPacketFilter.CommandResult(result.exitCode(), result.output());
    }

    private static LinuxFirewall.CommandResult linuxResult(PrivilegeRunner.CommandResult result) {
        return new LinuxFirewall.CommandResult(result.exitCode(), result.output());
    }

    static final class ManagedFirewall implements FirewallBackend {
        private final FirewallBackend unprivileged;
        private final FirewallBackend privileged;
        private boolean adminReads;

        ManagedFirewall(FirewallBackend unprivileged, FirewallBackend privileged) {
            this.unprivileged = Objects.requireNonNull(unprivileged);
            this.privileged = Objects.requireNonNull(privileged);
        }

        void retryReadsWithAdministrator() {
            adminReads = true;
        }

        @Override
        public FirewallStatus status() throws IOException {
            return reader().status();
        }

        @Override
        public List<FirewallRule> listInbound() throws IOException {
            return reader().listInbound();
        }

        @Override
        public void add(FirewallRule rule) throws IOException {
            rememberLinuxTool();
            privileged.add(rule);
        }

        @Override
        public void remove(FirewallRule rule) throws IOException {
            rememberLinuxTool();
            privileged.remove(rule);
        }

        private void rememberLinuxTool() {
            if (unprivileged instanceof LinuxFirewall reader && privileged instanceof LinuxFirewall writer) {
                writer.rememberDetectedTool(reader);
            }
        }

        private FirewallBackend reader() {
            return adminReads ? privileged : unprivileged;
        }
    }
}
