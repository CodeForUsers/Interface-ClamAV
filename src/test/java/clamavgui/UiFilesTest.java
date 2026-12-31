package clamavgui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiFilesTest {
    @Test
    void earthTextureIsEmbeddedForTheDesktopWindow(@TempDir Path temp) throws Exception {
        Path image = Path.of("src/main/resources/ui/earth.jpg");
        Files.copy(image, temp.resolve("earth.jpg"));
        UiFiles.writeEarthData(temp);
        String script = Files.readString(temp.resolve("earth-data.js"));
        assertTrue(script.startsWith("window.CLAMAV_EARTH=\"data:image/jpeg;base64,"));
        assertTrue(script.length() > 1000);
    }
}
