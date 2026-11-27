package pl.perigee.voir.transport;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * An established bidirectional connection to a peer.
 *
 * <p>Transport is role-agnostic: it knows nothing about host vs. viewer. It
 * just exposes the socket's byte streams. Which payloads flow in which
 * direction is decided entirely by the functional role (host or viewer) that
 * owns it.</p>
 */
public final class Transport {

    private final Socket socket;
    private final OutputStream out;
    private final InputStream in;

    public Transport(Socket socket) throws IOException {
        this.socket = socket;
        // Keepalive lets the OS report a peer that vanished silently; the
        // PeerWatchdog is the fast path, this is the backstop.
        try {
            socket.setKeepAlive(true);
        } catch (IOException ignored) {
            // Not supported everywhere; not fatal.
        }
        this.out = socket.getOutputStream();
        this.in = socket.getInputStream();
    }

    public OutputStream getOutputStream() {
        return out;
    }

    public InputStream getInputStream() {
        return in;
    }

    public boolean isClosed() {
        return socket.isClosed();
    }

    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Ignore close errors.
        }
    }

    public String remoteAddress() {
        return socket.getInetAddress().toString();
    }
}
