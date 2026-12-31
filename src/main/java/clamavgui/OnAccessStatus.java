package clamavgui;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.SocketChannel;

final class OnAccessStatus {
    private static final int CLAMD_TCP_PORT = 3310;
    private static final int CONNECT_TIMEOUT_MS = 500;

    private OnAccessStatus() {
    }

    static String describe(boolean linux, boolean clamdFound, boolean clamonaccFound, boolean clamdRunning) {
        if (!linux) {
            return Messages.get("onaccess.linuxOnly");
        }
        if (!clamdFound || !clamonaccFound) {
            return Messages.get("onaccess.missingComponents");
        }
        if (!clamdRunning) {
            return Messages.get("onaccess.clamdNotRunning");
        }
        return Messages.get("onaccess.found");
    }

    static String describeForCurrentEnvironment() {
        boolean linux = ClamAvLocator.isLinux();
        boolean clamdFound = ClamAvLocator.findClamd().isPresent();
        boolean clamonaccFound = ClamAvLocator.findClamonacc().isPresent();
        boolean clamdRunning = linux && clamdFound && clamonaccFound && clamdIsRunning();
        return describe(linux, clamdFound, clamonaccFound, clamdRunning);
    }

    static boolean clamdIsRunning() {
        if (tcpClamdReachable()) {
            return true;
        }
        return unixSocketClamdReachable(System.getenv("CLAMD_SOCKET"));
    }

    static boolean unixSocketClamdReachable(String socketPath) {
        if (socketPath == null || socketPath.isBlank()) {
            return false;
        }
        try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socketPath))) {
            return channel.isConnected();
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean tcpClamdReachable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", CLAMD_TCP_PORT), CONNECT_TIMEOUT_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

}