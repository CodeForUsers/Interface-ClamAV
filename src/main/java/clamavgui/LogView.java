package clamavgui;

import java.awt.Color;
import javax.swing.JTextPane;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

final class LogView extends JTextPane {
    private final StringBuilder transcript = new StringBuilder();

    LogView() {
        setEditable(false);
        setBackground(Theme.LOG_BG);
        setForeground(Theme.LOG_TEXT);
        setCaretColor(Theme.LOG_TEXT);
        setFont(Theme.monoFont(12.5f));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 14, 12, 14));
        showPlaceholder();
    }

    void showPlaceholder() {
        transcript.setLength(0);
        setText("");
        append(Messages.get("log.placeholder"), Theme.LOG_PLACEHOLDER);
    }

    void refreshPlaceholder() {
        if (transcript.isEmpty()) {
            showPlaceholder();
        }
    }

    void clearForRun() {
        transcript.setLength(0);
        setText("");
    }

    void appendLine(String line) {
        append(line + "\n", colorFor(line));
        transcript.append(line).append('\n');
    }

    String transcript() {
        return transcript.toString();
    }

    void refreshTheme() {
        setBackground(Theme.LOG_BG);
        setForeground(Theme.LOG_TEXT);
        setCaretColor(Theme.LOG_TEXT);
        String saved = transcript.toString();
        if (saved.isEmpty()) {
            showPlaceholder();
            return;
        }
        setText("");
        transcript.setLength(0);
        String[] lines = saved.split("\n", -1);
        int count = saved.endsWith("\n") ? lines.length - 1 : lines.length;
        for (int i = 0; i < count; i++) {
            appendLine(lines[i]);
        }
    }

    private void append(String text, Color color) {
        StyledDocument document = getStyledDocument();
        SimpleAttributeSet style = new SimpleAttributeSet();
        StyleConstants.setForeground(style, color);
        StyleConstants.setFontFamily(style, getFont().getFamily());
        StyleConstants.setFontSize(style, getFont().getSize());
        try {
            document.insertString(document.getLength(), text, style);
            setCaretPosition(document.getLength());
        } catch (BadLocationException ignored) {
            // The pane is append-only; a bad offset cannot come from user edits.
        }
    }

    private static Color colorFor(String line) {
        String upper = line.toUpperCase();
        if (upper.contains("FOUND") || upper.contains("INFECTED")) {
            return Theme.LOG_HIT;
        }
        if (upper.contains("ERROR") || upper.contains("FAILED")) {
            return Theme.LOG_HIT;
        }
        if (upper.endsWith(" OK") || upper.contains(": OK")) {
            return Theme.LOG_OK;
        }
        return Theme.LOG_TEXT;
    }
}
