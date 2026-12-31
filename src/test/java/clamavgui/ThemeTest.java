package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ThemeTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @AfterEach
    void restoreLight() {
        Theme.use(AppTheme.LIGHT);
        Theme.install();
    }

    @Test
    void lightPaletteKeepsCurrentBackgroundAndAccent() {
        Theme.use(AppTheme.LIGHT);
        Theme.install();
        assertEquals(new Color(0xE6EBE7), Theme.BACKGROUND);
        assertEquals(new Color(0x2C6844), Theme.ACCENT);
    }

    @Test
    void darkPaletteBackgroundIsDarkerThanLight() {
        Theme.use(AppTheme.LIGHT);
        Theme.install();
        Color light = Theme.BACKGROUND;
        Theme.use(AppTheme.DARK);
        Theme.install();
        assertTrue(brightness(Theme.BACKGROUND) < brightness(light));
    }

    @Test
    void arcValuesAreSixteen() {
        Theme.use(AppTheme.LIGHT);
        Theme.install();
        assertEquals(16, UIManager.getInt("Button.arc"));
        assertEquals(16, UIManager.getInt("Component.arc"));
        assertEquals(16, UIManager.getInt("TextComponent.arc"));
        assertEquals(16, UIManager.getInt("ProgressBar.arc"));
        assertEquals(16, UIManager.getInt("ScrollBar.thumbArc"));
    }

    private static int brightness(Color color) {
        return color.getRed() + color.getGreen() + color.getBlue();
    }
}
