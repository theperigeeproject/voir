package dev.remotedesktop.viewer;

import dev.remotedesktop.transport.ClientTransport;
import dev.remotedesktop.transport.TransportSource;

/**
 * A {@link ViewerConnection} that can also dial a host directly, exposing the
 * {@link #connect(String, int)} entry point used by the UI.
 *
 * <p>Delegates to the underlying {@link ClientTransport}. If the viewer is
 * backed by a server transport (reverse connection), this connect method is
 * simply absent — the UI wires against the concrete type instead.</p>
 */
public final class ConnectableViewerConnection extends ViewerConnection {

    private final ClientTransport clientTransport;

    public ConnectableViewerConnection(ClientTransport clientTransport) {
        super(clientTransport);
        this.clientTransport = clientTransport;
    }

    public void connect(String host, int port) {
        clientTransport.connect(host, port);
    }

    /** The currently configured dial target host (e.g. from a {@code -host} flag). */
    public String getHost() {
        return clientTransport.getHost();
    }

    /** The currently configured dial target port (e.g. from a {@code -port} flag). */
    public int getPort() {
        return clientTransport.getPort();
    }
}
