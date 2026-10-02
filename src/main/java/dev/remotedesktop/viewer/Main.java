package dev.remotedesktop.viewer;

import dev.remotedesktop.transport.ClientTransport;
import dev.remotedesktop.transport.TransportSource;

/**
 * Viewer functional role entry point: watches and controls a host.
 *
 * <p>By default the viewer dials out (client transport), but it can be pointed
 * at any {@code TransportSource} — e.g. a server transport for reverse
 * connections. The viewer role itself is transport-agnostic.</p>
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Voir viewer starting...");

        ClientTransport transport = new ClientTransport();

        ConnectableViewerConnection connection = new ConnectableViewerConnection(transport);
        ImageDecoder decoder = new ImageDecoder();
        Heartbeat heartbeat = new Heartbeat(connection);

        Thread transportThread = new Thread(transport::run, "transport");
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
