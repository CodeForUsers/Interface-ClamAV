package clamavgui;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class EngineLaunch {
    private EngineLaunch() {
    }

    static void prepare(ProcessBuilder builder, List<String> command) {
        if (builder == null || command == null || command.isEmpty()) {
            return;
        }
        Path executable;
        try {
            executable = Path.of(command.get(0)).toAbsolutePath().normalize();
        } catch (Exception e) {
            return;
        }
        Path engine = AppPaths.engineDir().toAbsolutePath().normalize();
        if (!executable.startsWith(engine)) {
            return;
        }
        Path libraries;
        try {
            libraries = EngineInstaller.findLibraryDir(engine);
        } catch (Exception e) {
            return;
        }
        if (libraries == null) {
            libraries = executable.getParent();
        }
        if (libraries == null) {
            return;
        }
        Map<String, String> environment = builder.environment();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String directory = libraries.toAbsolutePath().toString();
        if (os.contains("win")) {
            String path = environment.getOrDefault("Path", environment.getOrDefault("PATH", ""));
            environment.put("Path", directory + java.io.File.pathSeparator + path);
        } else if (os.contains("mac")) {
            environment.put("DYLD_LIBRARY_PATH", prepend(environment.get("DYLD_LIBRARY_PATH"), directory));
        } else {
            environment.put("LD_LIBRARY_PATH", prepend(environment.get("LD_LIBRARY_PATH"), directory));
        }
    }

    private static String prepend(String current, String directory) {
        if (current == null || current.isBlank()) {
            return directory;
        }
        return directory + java.io.File.pathSeparator + current;
    }
}
