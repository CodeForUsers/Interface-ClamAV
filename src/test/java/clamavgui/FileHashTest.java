package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileHashTest {
    @Test
    void sha256IsStableForKnownBytes(@TempDir Path temp) throws Exception {
        Path file = Files.writeString(temp.resolve("sample.txt"), "abc");
        assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                FileHash.sha256(file));
    }
}