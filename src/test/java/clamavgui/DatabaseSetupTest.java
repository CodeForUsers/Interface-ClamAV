package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseSetupTest {
    @TempDir
    Path temp;

    @Test
    void signatureDetectionLooksForCvdAndCld() throws Exception {
        Path empty = Files.createDirectory(temp.resolve("empty"));
        Path ready = Files.createDirectory(temp.resolve("ready"));
        Files.writeString(ready.resolve("daily.cld"), "db");

        assertFalse(SignatureStore.hasSignatures(empty));
        assertTrue(SignatureStore.hasSignatures(ready));
    }
}
