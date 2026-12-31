package clamavgui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

final class QuarantinePanel extends JPanel {
    final DefaultTableModel quarantineModel = new DefaultTableModel(new Object[] {
            Messages.get("table.original"), Messages.get("table.stored"), Messages.get("table.detection")
    }, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JTable quarantineTable = new JTable(quarantineModel);
    final JButton quarantineRestoreButton = new JButton(Messages.get("button.restore"));
    final JButton quarantineDeleteButton = new JButton(Messages.get("action.delete"));
    final JButton quarantineOpenFolderButton = new JButton(Messages.get("button.openFolder"));
    private final JScrollPane scroll;

    QuarantinePanel() {
        super(new BorderLayout(0, 8));
        setOpaque(false);
        quarantineTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        quarantineTable.setFillsViewportHeight(true);
        quarantineTable.getTableHeader().setReorderingAllowed(false);
        scroll = new JScrollPane(quarantineTable);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(quarantineRestoreButton);
        buttons.add(quarantineDeleteButton);
        buttons.add(quarantineOpenFolderButton);
        add(scroll, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        quarantineRestoreButton.setEnabled(false);
        quarantineDeleteButton.setEnabled(false);
    }

    void refreshLanguage() {
        quarantineRestoreButton.setText(Messages.get("button.restore"));
        quarantineDeleteButton.setText(Messages.get("action.delete"));
        quarantineOpenFolderButton.setText(Messages.get("button.openFolder"));
        quarantineModel.setColumnIdentifiers(new Object[] {
                Messages.get("table.original"), Messages.get("table.stored"), Messages.get("table.detection")
        });
    }

    void refreshTheme() {
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
    }
}
