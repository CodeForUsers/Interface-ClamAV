package clamavgui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;

final class SettingsPanel extends JPanel {
    final JLabel languageLabel = label(Messages.get("settings.language"));
    final JComboBox<AppLanguage> languageBox = new JComboBox<>(AppLanguage.values());
    final JLabel themeLabel = label(Messages.get("settings.theme"));
    final JComboBox<AppTheme> themeBox = new JComboBox<>(AppTheme.values());
    final JCheckBox autoUpdateBox = new JCheckBox(Messages.get("settings.autoUpdate"), true);
    final JButton updateButton = new JButton(Messages.get("button.update"));
    final JButton extraUpdateButton = new JButton(Messages.get("button.extraUpdate"));
    final JButton rulesButton = new JButton(Messages.get("button.rules"));
    final JButton dataButton = new JButton(Messages.get("button.data"));
    final JButton historyButton = new JButton(Messages.get("button.history"));
    final JButton aboutButton = new JButton(Messages.get("button.about"));

    SettingsPanel() {
        super(new BorderLayout(0, 12));
        setOpaque(false);
        JPanel selectors = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        selectors.setOpaque(false);
        selectors.add(languageLabel);
        selectors.add(languageBox);
        selectors.add(themeLabel);
        selectors.add(themeBox);
        autoUpdateBox.setOpaque(false);
        autoUpdateBox.setForeground(Theme.INK);
        JPanel options = new JPanel();
        options.setOpaque(false);
        options.setLayout(new javax.swing.BoxLayout(options, javax.swing.BoxLayout.Y_AXIS));
        options.add(selectors);
        options.add(autoUpdateBox);
        JPanel buttons = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 6));
        buttons.setOpaque(false);
        buttons.add(updateButton);
        buttons.add(extraUpdateButton);
        buttons.add(rulesButton);
        buttons.add(dataButton);
        buttons.add(historyButton);
        buttons.add(aboutButton);
        add(options, BorderLayout.NORTH);
        add(buttons, BorderLayout.CENTER);
        languageBox.setRenderer(new LanguageRenderer());
        languageBox.setSelectedItem(Messages.language());
        themeBox.setRenderer(new ThemeRenderer());
        themeBox.setSelectedItem(Theme.choice());
    }

    void refreshLanguage() {
        languageLabel.setText(Messages.get("settings.language"));
        themeLabel.setText(Messages.get("settings.theme"));
        autoUpdateBox.setText(Messages.get("settings.autoUpdate"));
        updateButton.setText(Messages.get("button.update"));
        extraUpdateButton.setText(Messages.get("button.extraUpdate"));
        rulesButton.setText(Messages.get("button.rules"));
        dataButton.setText(Messages.get("button.data"));
        historyButton.setText(Messages.get("button.history"));
        aboutButton.setText(Messages.get("button.about"));
        languageBox.repaint();
        themeBox.repaint();
    }

    void refreshTheme() {
        languageLabel.setForeground(Theme.INK);
        themeLabel.setForeground(Theme.INK);
        autoUpdateBox.setForeground(Theme.INK);
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(Theme.INK);
        return label;
    }

    private static final class LanguageRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(
                JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof AppLanguage language) {
                setText(language.nativeName());
            }
            return this;
        }
    }

    private static final class ThemeRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(
                JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof AppTheme theme) {
                setText(Messages.get(theme.labelKey()));
            }
            return this;
        }
    }
}
