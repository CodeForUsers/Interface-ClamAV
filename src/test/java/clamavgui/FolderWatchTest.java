package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FolderWatchTest {
    @Test
    void reportsANewFile(@TempDir Path temp) throws Exception {
        List<Path> seen = new CopyOnWriteArrayList<>();
        try (FolderWatch watch = FolderWatch.start(temp, seen::add)) {
            Path created = Files.writeString(temp.resolve("drop.txt"), "data");
            long deadline = System.currentTimeMillis() + 5000;
            while (seen.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
            }
            assertTrue(seen.stream().anyMatch(path -> path.getFileName().equals(created.getFileName())));
        }
    }

    @Test
    void ignoresPreferencesAndScheduleAppWrites() {
        assertTrue(FolderWatch.isIgnoredAppWrite(AppPaths.preferencesFile()));
        assertTrue(FolderWatch.isIgnoredAppWrite(AppPaths.scheduleFile()));
    }

    @Test
    void stillReportsUserFilesInWatchedDirectory(@TempDir Path temp) throws Exception {
        Path userFile = temp.resolve("informe.pdf");
        assertFalse(FolderWatch.isIgnoredAppWrite(userFile));
    }
}