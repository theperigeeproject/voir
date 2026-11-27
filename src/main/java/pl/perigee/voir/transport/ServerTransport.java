package pl.perigee.voir.transport;

import pl.perigee.voir.LoopRunner;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Transport role: server. Listens on a port and maintains a single active
 * {@link Transport} at a time.
 *
 * <p>This is purely about who listens. It does not know whether the peer is a
 * host or a viewer — that is decided by the functional role consuming
 * {@link #current()}.</p>
 */
public final class ServerTransport extends LoopRunner implements TransportSource {

    public static final int DEFAULT_PORT = 5069;

    private final ServerSocket serverSocket;
    private volatile Transport current;

    public ServerTransport() {
        this(DEFAULT_PORT);
    }

    public ServerTransport(int port) {
        super("transport", 50);
        try {
            this.serverSocket = new ServerSocket(port);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to open server socket on port " + port, e);
        }
    }

    @Override
    protected void tick() {
        if (current != null) {
            if (!current.isClosed()) {
                return; // Still serving an active connection.
            }
            current = null; // Peer dropped; accept a new one.
        }
        try {
            Socket socket = serverSocket.accept();
            current = new Transport(socket);
            System.out.println("Peer connected: " + current.remoteAddress());
        } catch (IOException e) {
            handleException(e);
        }
    }

    @Override
    protected void handleException(Throwable t) {
        // A closed server socket during shutdown is expected; swallow the noise.
        if (t instanceof IOException && serverSocket.isClosed()) {
            return;
        }
        super.handleException(t);
    }

    @Override
    public Transport current() {
        return current;
    }

    /** The actual port this server is listening on (useful when bound to port 0). */
    public int getPort() {
        return serverSocket.getLocalPort();
    }

    /** Closes the listening socket and any active connection. */
    public void close() {
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // Ignore.
        }
        Transport t = current;
        if (t != null) {
            t.close();
        }
        current = null;
    }
}
