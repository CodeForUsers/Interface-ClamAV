package clamavgui;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class EngineInstaller {
    private EngineInstaller() {
    }

    static void installArchive(Path archive, Path engineDir, String version) throws IOException {
        installArchive(archive, engineDir, version, new AtomicBoolean(false));
    }

    static void installArchive(Path archive, Path engineDir, String version, AtomicBoolean cancelled) throws IOException {
        Path staging = stagingDir(engineDir);
        deleteTree(staging);
        Files.createDirectories(staging);
        try {
            extract(archive, staging, cancelled);
            markExecutables(staging);
            relocateMacLibraries(staging);
            if (findClamscan(staging) == null) {
                throw new IOException("clamscan");
            }
            Files.writeString(staging.resolve("version.txt"), version + "\n");
            promote(staging, engineDir);
        } catch (IOException e) {
            deleteTree(staging);
            throw e;
        }
    }

    static void extract(Path archive, Path destination, AtomicBoolean cancelled) throws IOException {
        String name = archive.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".zip")) {
            unzip(archive, destination, cancelled);
            return;
        }
        if (name.endsWith(".pkg")) {
            expandPkg(archive, destination, cancelled);
            return;
        }
        if (name.endsWith(".deb")) {
            extractDeb(archive, destination, cancelled);
            return;
        }
        if (name.endsWith(".rpm")) {
            extractRpm(archive, destination, cancelled);
            return;
        }
        throw new IOException("package");
    }

    static Path findClamscan(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return null;
        }
        try (Stream<Path> walk = Files.walk(root, 8)) {
            return walk
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String file = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return file.equals("clamscan") || file.equals("clamscan.exe");
                    })
                    .findFirst()
                    .orElse(null);
        }
    }

    static Path findLibraryDir(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return null;
        }
        try (Stream<Path> walk = Files.walk(root, 8)) {
            return walk
                    .filter(Files::isRegularFile)
                    .map(Path::getParent)
                    .filter(dir -> dir != null && containsLibrary(dir))
                    .findFirst()
                    .orElse(null);
        }
    }

    private static boolean containsLibrary(Path dir) {
        try (Stream<Path> files = Files.list(dir)) {
            return files.anyMatch(path -> {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                return name.startsWith("libclamav.") || name.startsWith("libclamav-")
                        || name.equals("libclamav.dll") || name.equals("clamav.dll");
            });
        } catch (IOException e) {
            return false;
        }
    }

    private static void unzip(Path archive, Path destination, AtomicBoolean cancelled) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                checkCancelled(cancelled);
                Path target = safeResolve(destination, entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void expandPkg(Path archive, Path destination, AtomicBoolean cancelled) throws IOException {
        Path expanded = destination.resolve("pkg");
        Files.createDirectories(expanded);
        run(List.of("pkgutil", "--expand", archive.toString(), expanded.resolve("root").toString()), destination, null, null);
        try (Stream<Path> packages = Files.list(expanded.resolve("root"))) {
            for (Path pkg : packages.filter(path -> path.getFileName().toString().endsWith(".pkg")).toList()) {
                checkCancelled(cancelled);
                Path payload = pkg.resolve("Payload");
                if (!Files.isRegularFile(payload)) {
                    continue;
                }
                Path unpacked = destination.resolve(pkg.getFileName().toString());
                Files.createDirectories(unpacked);
                Path cpio = destination.resolve(pkg.getFileName().toString() + ".cpio");
                gunzip(payload, cpio);
                run(List.of("cpio", "-id"), unpacked, cpio, null);
                Files.deleteIfExists(cpio);
            }
        }
        clearQuarantine(destination);
    }

    private static void extractDeb(Path archive, Path destination, AtomicBoolean cancelled) throws IOException {
        Path work = destination.resolve("deb");
        Files.createDirectories(work);
        run(List.of("ar", "x", archive.toAbsolutePath().toString()), work, null, null);
        Path data;
        try (Stream<Path> files = Files.list(work)) {
            data = files.filter(path -> path.getFileName().toString().startsWith("data.tar")).findFirst().orElse(null);
        }
        if (data == null) {
            throw new IOException("deb");
        }
        checkCancelled(cancelled);
        run(List.of("tar", "-xf", data.toAbsolutePath().toString(), "-C", destination.toAbsolutePath().toString()), destination, null, null);
        deleteTree(work);
    }

    private static void extractRpm(Path archive, Path destination, AtomicBoolean cancelled) throws IOException {
        Path cpio = destination.resolve("payload.cpio");
        run(List.of("rpm2cpio", archive.toAbsolutePath().toString()), destination, null, cpio);
        checkCancelled(cancelled);
        run(List.of("cpio", "-id"), destination, cpio, null);
        Files.deleteIfExists(cpio);
    }

    private static void gunzip(Path source, Path destination) throws IOException {
        try (InputStream in = new java.util.zip.GZIPInputStream(Files.newInputStream(source));
             OutputStream out = Files.newOutputStream(destination)) {
            in.transferTo(out);
        }
    }

    private static void run(List<String> command, Path directory, Path stdin, Path stdout) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        if (stdin != null) {
            builder.redirectInput(stdin.toFile());
        }
        if (stdout != null) {
            builder.redirectOutput(stdout.toFile());
        } else {
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        }
        try {
            Process process = builder.start();
            int code = process.waitFor();
            if (code != 0) {
                throw new IOException(command.get(0));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("cancelled", e);
        }
    }

    private static void promote(Path staging, Path engineDir) throws IOException {
        Path previous = engineDir.resolveSibling(engineDir.getFileName() + "-previous");
        deleteTree(previous);
        if (Files.exists(engineDir)) {
            Files.move(engineDir, previous, StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            Files.move(staging, engineDir, StandardCopyOption.REPLACE_EXISTING);
            deleteTree(previous);
        } catch (IOException e) {
            if (!Files.exists(engineDir) && Files.exists(previous)) {
                Files.move(previous, engineDir, StandardCopyOption.REPLACE_EXISTING);
            }
            throw e;
        }
    }

    private static Path stagingDir(Path engineDir) {
        return engineDir.resolveSibling(engineDir.getFileName() + "-staging");
    }

    private static Path safeResolve(Path root, String name) throws IOException {
        Path base = root.toAbsolutePath().normalize();
        Path target = base.resolve(name).normalize();
        if (!target.startsWith(base)) {
            throw new IOException("path");
        }
        return target;
    }

    private static void checkCancelled(AtomicBoolean cancelled) throws IOException {
        if (cancelled != null && cancelled.get()) {
            throw new IOException("cancelled");
        }
    }

    private static void clearQuarantine(Path root) {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.filter(Files::isRegularFile).toList()) {
                try {
                    new ProcessBuilder("xattr", "-d", "com.apple.quarantine", path.toString())
                            .redirectErrorStream(true)
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .start()
                            .waitFor();
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static void markExecutables(Path root) throws IOException {
        if (!Files.isDirectory(root) || System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.filter(Files::isRegularFile).toList()) {
                Path parent = path.getParent();
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                if ((parent != null && "bin".equals(parent.getFileName().toString()))
                        || name.startsWith("clam")
                        || name.startsWith("freshclam")
                        || name.startsWith("sigtool")) {
                    path.toFile().setExecutable(true, false);
                }
            }
        }
    }

    private static void relocateMacLibraries(Path root) throws IOException {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
            return;
        }
        Path libraries = findLibraryDir(root);
        if (libraries == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.filter(Files::isRegularFile).toList()) {
                if (!isMachO(path)) {
                    continue;
                }
                String rpath = macRpath(path.getParent(), libraries);
                runAllowingFailure(List.of("install_name_tool", "-add_rpath", rpath, path.toString()), root);
                run(List.of("codesign", "--force", "--sign", "-", path.toString()), root, null, null);
            }
        }
    }

    private static String macRpath(Path binaryDir, Path libraries) {
        Path relative = binaryDir.toAbsolutePath().normalize().relativize(libraries.toAbsolutePath().normalize());
        String text = relative.toString().replace('\\', '/');
        if (text.isBlank() || ".".equals(text)) {
            return "@loader_path";
        }
        return "@loader_path/" + text;
    }

    private static boolean isMachO(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            byte[] magic = in.readNBytes(4);
            if (magic.length < 4) {
                return false;
            }
            int value = ((magic[0] & 0xff) << 24) | ((magic[1] & 0xff) << 16) | ((magic[2] & 0xff) << 8) | (magic[3] & 0xff);
            if (value == 0xFEEDFACE || value == 0xFEEDFACF || value == 0xCEFAEDFE || value == 0xCFFAEDFE
                    || value == 0xCAFEBABF || value == 0xBFBAFECA) {
                return true;
            }
            if (value != 0xCAFEBABE && value != 0xBEBAFECA) {
                return false;
            }
            byte[] rest = in.readNBytes(4);
            if (rest.length < 4) {
                return false;
            }
            int arches = ((rest[0] & 0xff) << 24) | ((rest[1] & 0xff) << 16) | ((rest[2] & 0xff) << 8) | (rest[3] & 0xff);
            return arches > 0 && arches < 16;
        } catch (IOException e) {
            return false;
        }
    }

    private static void runAllowingFailure(List<String> command, Path directory) {
        try {
            run(command, directory, null, null);
        } catch (IOException ignored) {
        }
    }

    static void deleteTree(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> paths = new ArrayList<>(walk.sorted(Comparator.reverseOrder()).toList());
            for (Path path : paths) {
                Files.deleteIfExists(path);
            }
        }
    }
}
