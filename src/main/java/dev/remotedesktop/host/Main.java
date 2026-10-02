package dev.remotedesktop.host;

import dev.remotedesktop.transport.ServerTransport;

/**
 * Host functional role entry point: shares this machine's screen.
 *
 * <p>By default the host listens (server transport), but it can be pointed at
 * any {@code TransportSource} — e.g. a client transport for reverse
 * connections. The host role itself is transport-agnostic.</p>
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Voir host starting...");

        ServerTransport transport = new ServerTransport();

        ScreenHarvester harvester = new ScreenHarvester();
        Compressor compressor = new Compressor();
        CursorTracker cursorTracker = new CursorTracker();
        HostConnection connection = new HostConnection(transport);

        Thread transportThread = new Thread(transport::run, "transport");
        Thread harvesterThread = new Thread(harvester::run, "screen-harvester");
        Thread compressorThread = new Thread(compressor::run, "compressor");
        Thread cursorThread = new Thread(cursorTracker::run, "cursor-tracker");
        Thread connectionThread = new Thread(connection::run, "host-connection");

        transportThread.setDaemon(true);
        harvesterThread.setDaemon(true);
        compressorThread.setDaemon(true);
        cursorThread.setDaemon(true);
        connectionThread.setDaemon(true);

        transportThread.start();
        harvesterThread.start();
        compressorThread.start();
        cursorThread.start();
        connectionThread.start();

        System.out.println("Host running. Press Ctrl+C to stop.");

        HostMemory memory = HostMemory.getInstance();
        while (!memory.getKillswitch().get()) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        System.out.println("Host shutting down.");
    }
}
