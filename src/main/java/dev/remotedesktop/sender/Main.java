package dev.remotedesktop.sender;

import dev.remotedesktop.GcLoopRunner;
import dev.remotedesktop.LoopRunner;
import dev.remotedesktop.protocol.SuperKeyType;
import dev.remotedesktop.transport.ClientTransport;
import dev.remotedesktop.transport.TransportSource;

/**
 * Sender functional role entry point: shares this machine's screen.
 *
 * <p>The sender is transport-agnostic: it consumes whatever
 * {@link TransportSource} the root {@code Main} built (server = listen,
 * client = dial out for reverse connections).</p>
 */
public class Main {

    public static void main(String[] args) {
        // Kept for compatibility; the real dispatch happens in the root Main.
        throw new UnsupportedOperationException(
                "Use dev.remotedesktop.Main: java -jar voir.jar -sender <-server|-client>");
    }

    /** Starts the sender role against the given transport source. */
    public static void run(TransportSource transport) {
        run(transport, Runtime.getRuntime().availableProcessors(), SuperKeyType.AUTO);
    }

    /** Starts the sender role against the given transport source, with N worker threads. */
    public static void run(TransportSource transport, int workerThreads) {
        run(transport, workerThreads, SuperKeyType.AUTO);
    }

    /** Starts the sender role against the given transport source, with N worker threads and a super-key mapping. */
    public static void run(TransportSource transport, int workerThreads, SuperKeyType superKeyType) {
        System.out.println("Voir sender starting...");

        SenderMemory.getInstance().getSuperKeyType().set(superKeyType);

        if (transport instanceof ClientTransport clientTransport) {
            // Reverse/NAT mode: the sender dials out instead of listening.
            clientTransport.connect();
        }

        ScreenHarvester harvester = new ScreenHarvester();
        Compressor compressor = new Compressor(workerThreads);
        CursorTracker cursorTracker = new CursorTracker();
        SenderConnection connection = new SenderConnection(transport);
        GcLoopRunner gc = new GcLoopRunner(5000);

        Thread transportThread = new Thread(((LoopRunner) transport)::run, "transport");
        Thread harvesterThread = new Thread(harvester::run, "screen-harvester");
        Thread compressorThread = new Thread(compressor::run, "compressor");
        Thread cursorThread = new Thread(cursorTracker::run, "cursor-tracker");
        Thread connectionThread = new Thread(connection::run, "sender-connection");
        Thread gcThread = new Thread(gc::run, "gc");

        transportThread.setDaemon(true);
        harvesterThread.setDaemon(true);
        compressorThread.setDaemon(true);
        cursorThread.setDaemon(true);
        connectionThread.setDaemon(true);
        gcThread.setDaemon(true);

        transportThread.start();
        harvesterThread.start();
        compressorThread.start();
        cursorThread.start();
        connectionThread.start();
        gcThread.start();

        System.out.println("Sender running. Press Ctrl+C to stop.");

        SenderMemory memory = SenderMemory.getInstance();
        while (!memory.getKillswitch().get()) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        System.out.println("Sender shutting down.");
    }
}
