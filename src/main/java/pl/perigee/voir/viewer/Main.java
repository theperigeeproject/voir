package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.TransportSource;

/**
 * Viewer functional role entry point: watches and controls a sender.
 *
 * <p>The viewer is transport-agnostic: it consumes whatever
 * {@link TransportSource} the root {@code Main} built. With a client transport
 * it can dial (and the UI exposes a Connect dialog); with a server transport it
 * simply waits for the sender to connect.</p>
 */
public class Main {

    public static void main(String[] args) {
        // Kept for compatibility; the real dispatch happens in the root Main.
        throw new UnsupportedOperationException(
                "Use pl.perigee.voir.Main: java -jar voir.jar -viewer <-server|-client>");
    }

    /** Starts the viewer role against the given transport source. */
    public static void run(TransportSource transport) {
        run(transport, ViewerMemory.getInstance().getPeerTimeoutMs().get());
    }

    /**
     * Starts the viewer role with an explicit host-silence timeout for the
     * {@link HostWatchdog}: how long the host may go without answering a
     * heartbeat before the viewer drops the connection and reconnects.
     */
    public static void run(TransportSource transport, int peerTimeoutMs) {
        run(transport, peerTimeoutMs, false);
    }

    /**
     * Starts the viewer with an optional read-only flag: when true, the viewer
     * watches without forwarding any input (mouse/keyboard), while still sending
     * streaming control (AUTO/DUMP) and heartbeats (NOOP).
     */
    public static void run(TransportSource transport, int peerTimeoutMs, boolean readOnly) {
        System.out.println("Voir viewer starting...");

        ViewerMemory.getInstance().getPeerTimeoutMs().set(Math.max(1, peerTimeoutMs));

        ViewerConnection connection;
        if (transport instanceof ClientTransport clientTransport) {
            connection = new ConnectableViewerConnection(clientTransport);
        } else {
            connection = new ViewerConnection(transport);
        }

        ImageDecoder decoder = new ImageDecoder();
        Heartbeat heartbeat = new Heartbeat(connection);
        HostWatchdog watchdog = new HostWatchdog(transport);

        Thread transportThread = new Thread(((LoopRunner) transport)::run, "transport");
        Thread connectionThread = new Thread(connection::run, "viewer-connection");
        Thread decoderThread = new Thread(decoder::run, "image-decoder");
        Thread heartbeatThread = new Thread(heartbeat::run, "heartbeat");
        Thread watchdogThread = new Thread(watchdog::run, "host-watchdog");

        transportThread.setDaemon(true);
        connectionThread.setDaemon(true);
        decoderThread.setDaemon(true);
        heartbeatThread.setDaemon(true);
        watchdogThread.setDaemon(true);

        transportThread.start();
        connectionThread.start();
        decoderThread.start();
        heartbeatThread.start();
        watchdogThread.start();

        ViewerFrame frame = new ViewerFrame(connection, readOnly);
        frame.showFrame();

        System.out.println("Viewer running.");
    }
}
