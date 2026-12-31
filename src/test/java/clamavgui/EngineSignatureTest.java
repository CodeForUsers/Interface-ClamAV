package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EngineSignatureTest {
    @TempDir
    Path temp;

    @Test
    void rejectsPackageWhenSignatureDoesNotMatch() throws Exception {
        Path file = temp.resolve("clamav.pkg");
        Path signature = temp.resolve("clamav.pkg.sig");
        Files.writeString(file, "paquete");
        Files.writeString(signature, "firma-invalida");

        assertFalse(EngineSignature.verify(file, signature, EngineSignature.bundledKey()));
    }
}
