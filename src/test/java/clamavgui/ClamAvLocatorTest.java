package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClamAvLocatorTest {
    @TempDir
    Path temp;

    @Test
    void findKeepsSearchingForClamdscanInLaterDirectory() throws Exception {
        Path first = Files.createDirectories(temp.resolve("first"));
        Path second = Files.createDirectories(temp.resolve("second"));
        stubExecutable(first.resolve("clamscan"));
        stubExecutable(first.resolve("freshclam"));
        stubExecutable(second.resolve("clamdscan"));

        Optional<ClamAvLocator.Tools> tools = ClamAvLocator.findInDirs(List.of(first, second));

        assertTrue(tools.isPresent());
        assertEquals(first.resolve("clamscan"), tools.get().clamscan());
        assertEquals(first.resolve("freshclam"), tools.get().freshclam());
        assertEquals(second.resolve("clamdscan"), tools.get().clamdscan());
    }

    @Test
    void findClamdInSbinStyleDirectory() throws Exception {
        Path sbin = Files.createDirectories(temp.resolve("usr-sbin"));
        stubExecutable(sbin.resolve("clamd"));

        Optional<Path> clamd = ClamAvLocator.findClamdInDirs(List.of(sbin));

        assertTrue(clamd.isPresent());
        assertEquals(sbin.resolve("clamd"), clamd.get());
    }

    @Test
    void searchDaemonDirsIncludesStandardSbinPathsOnUnix() {
        if (ClamAvLocator.isWindows()) {
            return;
        }
        List<Path> dirs = ClamAvLocator.searchDaemonDirs();
        assertTrue(dirs.contains(Path.of("/usr/sbin")));
        assertTrue(dirs.contains(Path.of("/usr/local/sbin")));
        assertTrue(dirs.contains(Path.of("/opt/homebrew/sbin")));
        assertTrue(dirs.contains(Path.of("/opt/local/sbin")));
    }

    @Test
    void findStillRequiresOnlyClamscan() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("only-clamscan"));
        stubExecutable(dir.resolve("clamscan"));

        Optional<ClamAvLocator.Tools> tools = ClamAvLocator.findInDirs(List.of(dir));

        assertTrue(tools.isPresent());
        assertEquals(dir.resolve("clamscan"), tools.get().clamscan());
        assertEquals(null, tools.get().freshclam());
        assertEquals(null, tools.get().clamdscan());
    }

    private static void stubExecutable(Path path) throws Exception {
        Files.writeString(path, "#!/bin/sh\n");
        if (!path.toFile().setExecutable(true)) {
            throw new IllegalStateException("could not mark executable: " + path);
        }
    }
}