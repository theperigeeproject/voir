package dev.remotedesktop.viewer;

import dev.remotedesktop.LoopRunner;
import dev.remotedesktop.transport.ClientTransport;
import dev.remotedesktop.transport.TransportSource;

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
                "Use dev.remotedesktop.Main: java -jar voir.jar -viewer <-server|-client>");
    }

    /** Starts the viewer role against the given transport source. */
    public static void run(TransportSource transport) {
        System.out.println("Voir viewer starting...");

        ViewerConnection connection;
        if (transport instanceof ClientTransport clientTransport) {
            connection = new ConnectableViewerConnection(clientTransport);
        } else {
            connection = new ViewerConnection(transport);
        }

        ImageDecoder decoder = new ImageDecoder();
        Heartbeat heartbeat = new Heartbeat(connection);

        Thread transportThread = new Thread(((LoopRunner) transport)::run, "transport");
        Thread connectionThread = new Thread(connection::run, "viewer-connection");
        Thread decoderThread = new Thread(decoder::run, "image-decoder");
        Thread heartbeatThread = new Thread(heartbeat::run, "heartbeat");

        transportThread.setDaemon(true);
        connectionThread.setDaemon(true);
        decoderThread.setDaemon(true);
        heartbeatThread.setDaemon(true);

        transportThread.start();
        connectionThread.start();
        decoderThread.start();
        heartbeatThread.start();

        ViewerFrame frame = new ViewerFrame(connection);
        frame.showFrame();

        System.out.println("Viewer running.");
    }
}
