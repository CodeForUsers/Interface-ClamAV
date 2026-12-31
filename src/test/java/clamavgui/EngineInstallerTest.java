package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EngineInstallerTest {
    @TempDir
    Path temp;

    @Test
    void installsExtractedEngineAndRecordsVersion() throws Exception {
        Path archive = temp.resolve("clamav.zip");
        writeZip(archive, "clamav/bin/clamscan", "#!/bin/sh\n");
        Path engine = temp.resolve("engine");

        EngineInstaller.installArchive(archive, engine, "1.5.5");

        assertTrue(Files.isRegularFile(engine.resolve("clamav/bin/clamscan")));
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            assertTrue(Files.isExecutable(engine.resolve("clamav/bin/clamscan")));
        }
        assertEquals("1.5.5", Files.readString(engine.resolve("version.txt")).trim());
    }

    @Test
    void failedInstallKeepsPreviousEngine() throws Exception {
        Path engine = temp.resolve("engine");
        Files.createDirectories(engine);
        Files.writeString(engine.resolve("version.txt"), "1.5.4\n");
        Files.writeString(engine.resolve("keep.txt"), "anterior");
        Path broken = temp.resolve("broken.zip");
        Files.writeString(broken, "esto no es un zip");

        assertThrows(IOException.class, () -> EngineInstaller.installArchive(broken, engine, "1.5.5"));

        assertEquals("anterior", Files.readString(engine.resolve("keep.txt")));
        assertEquals("1.5.4", Files.readString(engine.resolve("version.txt")).trim());
        assertFalse(Files.exists(temp.resolve("engine-staging")));
    }

    private static void writeZip(Path archive, String entry, String contents) throws Exception {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(contents.getBytes());
            zip.closeEntry();
        }
    }
}
