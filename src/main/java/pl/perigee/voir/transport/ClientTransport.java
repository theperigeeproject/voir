package pl.perigee.voir.transport;

import pl.perigee.voir.LoopRunner;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Transport role: client. Dials a host/port on demand and maintains a single
 * active {@link Transport}, reconnecting after a delay if the connection
 * fails or drops.
 *
 * <p>This is purely about who dials. It does not know whether the peer is a
 * host or a viewer — that is decided by the functional role consuming
 * {@link #current()}.</p>
 */
public final class ClientTransport extends LoopRunner implements TransportSource {

    public static final String DEFAULT_HOST = "localhost";
    public static final int DEFAULT_PORT = 5069;
    public static final int DEFAULT_RECONNECT_MS = 2000;

    private volatile String host;
    private volatile int port;
    private final int reconnectMs;

    /** Gate: the loop runs dry until {@link #connect(String, int)} is called. */
    private final AtomicBoolean launched = new AtomicBoolean(false);

    private volatile Transport current;

    public ClientTransport() {
        this(DEFAULT_HOST, DEFAULT_PORT);
    }

    public ClientTransport(String host, int port) {
        this(host, port, DEFAULT_RECONNECT_MS);
    }

    public ClientTransport(String host, int port, int reconnectMs) {
        super("transport", 50);
        this.host = host;
        this.port = port;
        this.reconnectMs = reconnectMs;
    }

    @Override
    protected boolean shouldSkip() {
        return !launched.get();
    }

    @Override
    protected void tick() {
        if (current != null && !current.isClosed()) {
            return; // Still connected.
        }
        if (current != null) {
            // Dropped. Pause here too: a proxy whose target is down accepts every
            // dial and hangs up at once, so the dial itself never fails.
            current = null;
            sleep(reconnectMs);
        }
        try {
            current = new Transport(new Socket(host, port));
            System.out.println("Connected to " + host + ":" + port);
        } catch (IOException e) {
            System.out.println("Connection to " + host + ":" + port
                    + " failed; retrying in " + reconnectMs + "ms");
            sleep(reconnectMs);
        }
    }

    /**
     * Sets the target host/port and starts the connection loop. Drops any
     * existing connection first.
     */
    public void connect(String host, int port) {
        this.host = host;
        this.port = port;
        closeCurrent();
        launched.set(true);
    }

    /** Starts the connection loop using the currently configured host/port. */
    public void connect() {
        launched.set(true);
    }

    @Override
    public Transport current() {
        return current;
    }

    /** The currently configured dial target host. */
    public String getHost() {
        return host;
    }

    /** The currently configured dial target port. */
    public int getPort() {
        return port;
    }

    /** Closes any active connection. */
    public void close() {
        closeCurrent();
    }

    private void closeCurrent() {
        if (current != null) {
            current.close();
        }
        current = null;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
