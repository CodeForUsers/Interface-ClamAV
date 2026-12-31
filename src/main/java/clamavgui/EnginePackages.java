package clamavgui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class EnginePackages {
    private EnginePackages() {
    }

    static String fileName(String version, String osName, String arch, boolean linuxRpm) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String cpu = arch == null ? "" : arch.toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String windows = cpu.contains("aarch64") || cpu.contains("arm") ? "arm64"
                    : cpu.contains("86") && !cpu.contains("64") ? "win32" : "x64";
            return "clamav-" + version + ".win." + windows + ".zip";
        }
        if (os.contains("mac")) {
            return "clamav-" + version + ".macos.universal.pkg";
        }
        String linuxArch = cpu.contains("aarch64") || cpu.contains("arm") ? "aarch64" : "x86_64";
        return "clamav-" + version + ".linux." + linuxArch + (linuxRpm ? ".rpm" : ".deb");
    }

    static String currentFileName(String version) {
        return fileName(
                version,
                System.getProperty("os.name", ""),
                System.getProperty("os.arch", ""),
                linuxUsesRpm());
    }

    static boolean linuxUsesRpm() {
        if (Files.exists(Path.of("/etc/debian_version"))) {
            return false;
        }
        return Files.exists(Path.of("/etc/redhat-release"))
                || Files.exists(Path.of("/etc/SuSE-release"))
                || Files.exists(Path.of("/usr/bin/rpm"));
    }
}
