package clamavgui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ApplicationJarTest {
    @Test
    void javaExecutableIsAnAbsoluteExistingFile() {
        Path java = ApplicationJar.javaExecutable();
        assertTrue(java.isAbsolute());
        assertTrue(Files.isRegularFile(java));
    }

    @Test
    void classFileRunsDoNotResolveAJar() {
        assertTrue(ApplicationJar.runningJar().isEmpty());
    }
}
