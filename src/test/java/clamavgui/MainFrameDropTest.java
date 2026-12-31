package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.TransferHandler.TransferSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainFrameDropTest {
    @TempDir
    Path temp;

    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void childComponentsExposeFileDropHandler() throws Exception {
        MainFrame frame = onEdt(MainFrame::new);
        JComponent contentPane = onEdt(() -> (JComponent) frame.getContentPane());
        JTextField targetField = field(frame, "targetField");
        JTextArea exclusionsArea = field(frame, "exclusionsArea");
        assertNotNull(contentPane.getTransferHandler());
        assertNotNull(targetField.getTransferHandler());
        assertNotNull(exclusionsArea.getTransferHandler());
        assertTrue(contentPane.getTransferHandler().canImport(fileListSupport(contentPane, tempFile("on-pane.txt"))));
        assertTrue(targetField.getTransferHandler().canImport(fileListSupport(targetField, tempFile("on-field.txt"))));
        assertTrue(exclusionsArea.getTransferHandler().canImport(fileListSupport(exclusionsArea, tempFile("on-exclusions.txt"))));
    }

    @Test
    void fileDropOnChildUpdatesTargetsInDriveMode() throws Exception {
        Path dropped = tempFile("solo.txt");
        MainFrame frame = onEdt(MainFrame::new);
        JRadioButton driveMode = field(frame, "driveMode");
        onEdt(() -> driveMode.setSelected(true));

        JTextArea exclusionsArea = field(frame, "exclusionsArea");
        TransferHandler handler = exclusionsArea.getTransferHandler();
        assertTrue(handler.importData(fileListSupport(exclusionsArea, dropped)));

        JTextField targetField = field(frame, "targetField");
        assertEquals(dropped.toAbsolutePath().toString(), targetField.getText());
        assertTrue(targetField.isVisible());

        @SuppressWarnings("unchecked")
        List<Path> targets = (List<Path>) invoke(frame, "scanTargets");
        assertEquals(1, targets.size());
        assertEquals(dropped.toAbsolutePath(), targets.getFirst());
    }

    private Path tempFile(String name) throws IOException {
        return Files.writeString(temp.resolve(name), "x");
    }

    private static TransferSupport fileListSupport(java.awt.Component component, Path file) {
        Transferable transferable = new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[] {DataFlavor.javaFileListFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new UnsupportedFlavorException(flavor);
                }
                return List.of(file.toFile());
            }
        };
        return new TransferSupport(component, transferable);
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        final Object[] result = new Object[1];
        final Exception[] error = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = action.call();
            } catch (Exception e) {
                error[0] = e;
            }
        });
        if (error[0] != null) {
            throw error[0];
        }
        @SuppressWarnings("unchecked")
        T typed = (T) result[0];
        return typed;
    }

    private static void onEdt(Runnable action) throws Exception {
        onEdt(() -> {
            action.run();
            return null;
        });
    }

    @FunctionalInterface
    private interface Callable<T> {
        T call() throws Exception;
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private static Object invoke(Object target, String name) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }
}