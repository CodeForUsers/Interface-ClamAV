package clamavgui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import me.friwi.jcefmaven.CefAppBuilder;
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.callback.CefDragData;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefDragHandler;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.handler.CefMessageRouterHandlerAdapter;
import org.cef.handler.CefRequestHandlerAdapter;
import org.cef.network.CefRequest;

final class WebDesktop extends JFrame implements UiBridge {
    private final JLabel splash = new JLabel(Messages.get("ui.preparing"), SwingConstants.CENTER);
    private final AppController controller;
    private CefApp cefApp;
    private CefClient client;
    private CefBrowser browser;
    private Path uiRoot;
    private volatile boolean windowFocused;

    WebDesktop() {
        super("ClamAV");
        controller = new AppController(this);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(720, 560));
        splash.setFont(splash.getFont().deriveFont(16f));
        add(splash, BorderLayout.CENTER);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                closeApp();
            }

            @Override
            public void windowGainedFocus(WindowEvent event) {
                windowFocused = true;
            }

            @Override
            public void windowLostFocus(WindowEvent event) {
                windowFocused = false;
            }
        });
        pack();
        setSize(1120, 760);
        setLocationRelativeTo(null);
    }

    void open() {
        setVisible(true);
        Thread starter = new Thread(this::startBrowser, "jcef-start");
        starter.start();
    }

    private void startBrowser() {
        try {
            SwingUtilities.invokeLater(() -> splash.setText(Messages.get("ui.downloading")));
            Path index = UiFiles.extract();
            uiRoot = index.getParent();
            CefAppBuilder builder = new CefAppBuilder();
            builder.setInstallDir(AppPaths.dataDir().resolve("jcef-bundle").toFile());
            Path cache = AppPaths.dataDir().resolve("jcef-cache");
            builder.getCefSettings().windowless_rendering_enabled = false;
            builder.getCefSettings().root_cache_path = cache.toString();
            builder.getCefSettings().cache_path = cache.resolve("cache").toString();
            builder.setAppHandler(new MavenCefAppHandlerAdapter() {
            });
            cefApp = builder.build();
            client = cefApp.createClient();
            CefMessageRouter.CefMessageRouterConfig config =
                    new CefMessageRouter.CefMessageRouterConfig("clamavQuery", "clamavQueryCancel");
            CefMessageRouter router = CefMessageRouter.create(config);
            router.addHandler(new CefMessageRouterHandlerAdapter() {
                @Override
                public boolean onQuery(
                        CefBrowser browser,
                        CefFrame frame,
                        long queryId,
                        String request,
                        boolean persistent,
                        CefQueryCallback callback) {
                    SwingUtilities.invokeLater(() -> {
                        try {
                            callback.success(controller.handle(request));
                        } catch (RuntimeException e) {
                            callback.failure(1, e.getMessage() == null ? "error" : e.getMessage());
                        }
                    });
                    return true;
                }
            }, true);
            client.addMessageRouter(router);
            client.addLoadHandler(new CefLoadHandlerAdapter() {
                @Override
                public void onLoadError(
                        CefBrowser browser,
                        CefFrame frame,
                        org.cef.handler.CefLoadHandler.ErrorCode errorCode,
                        String errorText,
                        String failedUrl) {
                    System.err.println("UI load error: " + errorCode + " " + errorText + " " + failedUrl);
                }
            });
            client.addDisplayHandler(new CefDisplayHandlerAdapter() {
                @Override
                public boolean onConsoleMessage(
                        CefBrowser browser,
                        org.cef.CefSettings.LogSeverity level,
                        String message,
                        String source,
                        int line) {
                    System.err.println("UI console: " + message + " (" + source + ":" + line + ")");
                    return false;
                }
            });
            client.addRequestHandler(new CefRequestHandlerAdapter() {
                @Override
                public boolean onBeforeBrowse(
                        CefBrowser browser,
                        CefFrame frame,
                        CefRequest request,
                        boolean userGesture,
                        boolean isRedirect) {
                    return !allowed(request.getURL());
                }
            });
            client.addDragHandler(new CefDragHandler() {
                @Override
                public boolean onDragEnter(CefBrowser browser, CefDragData dragData, int mask) {
                    Vector<String> names = new Vector<>();
                    if (dragData == null || !dragData.getFilePaths(names) || names.isEmpty()) {
                        return false;
                    }
                    List<String> paths = new ArrayList<>(names);
                    SwingUtilities.invokeLater(() -> controller.handle(
                            Json.stringify(java.util.Map.of("method", "dropPaths", "params", java.util.Map.of("paths", paths)))));
                    return true;
                }
            });
            String url = index.toUri().toString();
            SwingUtilities.invokeAndWait(() -> {
                controller.start();
                browser = client.createBrowser(url, false, false);
                getContentPane().removeAll();
                add(browser.getUIComponent(), BorderLayout.CENTER);
                revalidate();
                repaint();
            });
        } catch (Exception e) {
            SwingUtilities.invokeLater(() -> {
                splash.setText(Messages.get("ui.failed"));
                JOptionPane.showMessageDialog(this, Messages.get("ui.failed") + "\n" + e.getMessage());
            });
        }
    }

    @Override
    public void publish(String stateJson) {
        if (browser == null) {
            return;
        }
        String script = "window.clamavReceive && window.clamavReceive(JSON.parse(" + Json.stringify(stateJson) + "));";
        browser.executeJavaScript(script, browser.getURL(), 0);
    }

    @Override
    public boolean confirm(String title, String message) {
        int answer = JOptionPane.showConfirmDialog(
                this, message, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        return answer == JOptionPane.OK_OPTION;
    }

    @Override
    public void alert(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public List<Path> choose(boolean directoriesOnly, boolean multiple) {
        return AppController.chooseWithDialog(this, directoriesOnly, multiple);
    }

    @Override
    public void showSection(String sectionId) {
        if (browser == null) {
            return;
        }
        browser.executeJavaScript(
                "window.clamavShowSection && window.clamavShowSection(" + Json.stringify(sectionId) + ");",
                browser.getURL(),
                0);
    }

    @Override
    public boolean focused() {
        return windowFocused || isFocused();
    }

    private boolean allowed(String url) {
        if (url == null || uiRoot == null) {
            return false;
        }
        if ("about:blank".equals(url)) {
            return true;
        }
        try {
            URI uri = URI.create(url);
            if (!"file".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            Path file = Path.of(uri).toAbsolutePath().normalize();
            return file.startsWith(uiRoot.toAbsolutePath().normalize());
        } catch (Exception e) {
            return false;
        }
    }

    private void closeApp() {
        if (controller.needsQuarantineCloseWait()) {
            if (!confirm(Messages.get("close.title"), Messages.get("close.quarantineRunning"))) {
                return;
            }
            controller.stop();
            Timer waiter = new Timer(200, event -> {
                if (!controller.needsQuarantineCloseWait()) {
                    ((Timer) event.getSource()).stop();
                    finishClose();
                }
            });
            waiter.start();
            return;
        }
        finishClose();
    }

    private void finishClose() {
        controller.flushAndStop();
        if (browser != null) {
            browser.close(true);
        }
        if (client != null) {
            client.dispose();
        }
        if (cefApp != null) {
            cefApp.dispose();
        }
        dispose();
        System.exit(0);
    }
}
