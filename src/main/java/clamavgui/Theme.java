package clamavgui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Color;
import java.awt.Font;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.plaf.FontUIResource;

final class Theme {
    static Color BACKGROUND = new Color(0xE6EBE7);
    static Color SURFACE = new Color(0xF7F8F6);
    static Color INK = new Color(0x1B2420);
    static Color MUTED = new Color(0x4E5B55);
    static Color LINE = new Color(0xC9D2CB);
    static Color ACCENT = new Color(0x2C6844);
    static Color ACCENT_TEXT = new Color(0xF4F7F4);
    static Color DANGER = new Color(0x8C342C);
    static Color LOG_BG = new Color(0x1C2421);
    static Color LOG_TEXT = new Color(0xE4EBE6);
    static Color LOG_OK = new Color(0x8FCB9B);
    static Color LOG_HIT = new Color(0xF0A39A);
    static Color LOG_WARN = new Color(0xE2C27A);
    static Color LOG_PLACEHOLDER = new Color(0xB7C2BB);

    private static final Palette LIGHT = new Palette(
            new Color(0xE6EBE7),
            new Color(0xF7F8F6),
            new Color(0x1B2420),
            new Color(0x4E5B55),
            new Color(0xC9D2CB),
            new Color(0x2C6844),
            new Color(0xF4F7F4),
            new Color(0x8C342C),
            new Color(0x245738),
            new Color(0x1C2421),
            new Color(0xE4EBE6),
            new Color(0x8FCB9B),
            new Color(0xF0A39A),
            new Color(0xE2C27A),
            new Color(0xB7C2BB));

    private static final Palette DARK = new Palette(
            new Color(0x1A211E),
            new Color(0x242C28),
            new Color(0xE6EEE8),
            new Color(0xA3B0A8),
            new Color(0x3A4740),
            new Color(0x4C9A68),
            new Color(0xF4F7F4),
            new Color(0xE08A82),
            new Color(0x3E8558),
            new Color(0x121816),
            new Color(0xE4EBE6),
            new Color(0x8FCB9B),
            new Color(0xF0A39A),
            new Color(0xE2C27A),
            new Color(0x8A9890));

    private static AppTheme choice = AppTheme.LIGHT;
    private static Palette active = LIGHT;
    private static boolean darkLook;

    private Theme() {
    }

    static AppTheme choice() {
        return choice;
    }

    static void use(AppTheme theme) {
        choice = theme == null ? AppTheme.LIGHT : theme;
    }

    static void install() {
        applyPalette(resolveDark(choice));
        try {
            UIManager.setLookAndFeel(darkLook ? new FlatDarkLaf() : new FlatLightLaf());
        } catch (UnsupportedLookAndFeelException e) {
            throw new IllegalStateException(Messages.get("theme.failed"), e);
        }

        FontUIResource ui = new FontUIResource(uiFont(13f));
        UIManager.put("defaultFont", ui);
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.arc", 16);
        UIManager.put("Component.arc", 16);
        UIManager.put("TextComponent.arc", 16);
        UIManager.put("ProgressBar.arc", 16);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", ACCENT_TEXT);
        UIManager.put("Button.default.focusedBackground", ACCENT);
        UIManager.put("Button.default.hoverBackground", active.accentHover);
        UIManager.put("ScrollBar.thumbArc", 16);
        UIManager.put("ScrollBar.width", 10);
    }

    static Font uiFont(float size) {
        String os = System.getProperty("os.name", "").toLowerCase();
        String family = os.contains("win") ? "Segoe UI" : Font.SANS_SERIF;
        return new Font(family, Font.PLAIN, Math.round(size));
    }

    static Font monoFont(float size) {
        String os = System.getProperty("os.name", "").toLowerCase();
        String family = os.contains("win") ? "Consolas" : Font.MONOSPACED;
        return new Font(family, Font.PLAIN, Math.round(size));
    }

    static boolean systemPrefersDark() {
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("mac")) {
                return macPrefersDark();
            }
            if (os.contains("win")) {
                return windowsPrefersDark();
            }
            return linuxPrefersDark();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean resolveDark(AppTheme theme) {
        if (theme == AppTheme.DARK) {
            return true;
        }
        if (theme == AppTheme.SYSTEM) {
            return systemPrefersDark();
        }
        return false;
    }

    private static void applyPalette(boolean dark) {
        darkLook = dark;
        active = dark ? DARK : LIGHT;
        BACKGROUND = active.background;
        SURFACE = active.surface;
        INK = active.ink;
        MUTED = active.muted;
        LINE = active.line;
        ACCENT = active.accent;
        ACCENT_TEXT = active.accentText;
        DANGER = active.danger;
        LOG_BG = active.logBg;
        LOG_TEXT = active.logText;
        LOG_OK = active.logOk;
        LOG_HIT = active.logHit;
        LOG_WARN = active.logWarn;
        LOG_PLACEHOLDER = active.logPlaceholder;
    }

    private static boolean macPrefersDark() throws IOException, InterruptedException {
        String appearance = System.getProperty("apple.awt.application.appearance", "");
        if (!appearance.isBlank()) {
            return appearance.toLowerCase(Locale.ROOT).contains("dark");
        }
        String output = run(List.of("defaults", "read", "-g", "AppleInterfaceStyle"));
        return output.toLowerCase(Locale.ROOT).contains("dark");
    }

    private static boolean windowsPrefersDark() throws IOException, InterruptedException {
        String output = run(List.of(
                "reg",
                "query",
                "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                "/v",
                "AppsUseLightTheme"));
        Matcher matcher = Pattern.compile("0x([0-9a-fA-F]+)").matcher(output);
        if (!matcher.find()) {
            throw new IOException("theme detection failed");
        }
        return Integer.parseInt(matcher.group(1), 16) == 0;
    }

    private static boolean linuxPrefersDark() throws IOException, InterruptedException {
        try {
            String scheme = run(List.of(
                    "gsettings", "get", "org.gnome.desktop.interface", "color-scheme"));
            String value = scheme.toLowerCase(Locale.ROOT);
            if (value.contains("prefer-dark")) {
                return true;
            }
            if (value.contains("prefer-light") || value.contains("default")) {
                return false;
            }
        } catch (IOException ignored) {
            // Fall through to the GTK theme name when gsettings is unavailable.
        }
        String gtk = System.getenv("GTK_THEME");
        if (gtk != null && gtk.toLowerCase(Locale.ROOT).contains("dark")) {
            return true;
        }
        String desktop = System.getenv("XDG_CURRENT_DESKTOP");
        if (desktop != null && desktop.toLowerCase(Locale.ROOT).contains("dark")) {
            return true;
        }
        return false;
    }

    private static String run(List<String> command) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        boolean finished = process.waitFor(2, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("theme detection timed out");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
            throw new IOException("theme detection failed");
        }
        return output;
    }

    private record Palette(
            Color background,
            Color surface,
            Color ink,
            Color muted,
            Color line,
            Color accent,
            Color accentText,
            Color danger,
            Color accentHover,
            Color logBg,
            Color logText,
            Color logOk,
            Color logHit,
            Color logWarn,
            Color logPlaceholder) {
    }
}
