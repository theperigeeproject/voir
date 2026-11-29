package pl.perigee.voir.sender;

import pl.perigee.voir.GcLoopRunner;
import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.protocol.SuperKeyType;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.TransportSource;
import java.awt.AWTException;
import java.awt.GraphicsEnvironment;
import java.awt.Robot;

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
                "Use pl.perigee.voir.Main: java -jar voir.jar -sender <-server|-client>");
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
        run(transport, workerThreads, superKeyType, SenderMemory.getInstance().getPeerTimeoutMs().get());
    }

    /**
     * Starts the sender role with an explicit peer-silence timeout for the
     * {@link PeerWatchdog}: how long a connected (but mute) peer may stay silent
     * before its transport is closed and the sender is freed for the next one.
     */
    public static void run(TransportSource transport, int workerThreads, SuperKeyType superKeyType,
                           int peerTimeoutMs) {
        run(transport, workerThreads, superKeyType, peerTimeoutMs, false);
    }

    /**
     * Starts the sender role with an explicit peer-silence timeout and an
     * optional force-read-only flag: when true, the sender streams and answers
     * control commands but ignores every remote input command.
     */
    public static void run(TransportSource transport, int workerThreads, SuperKeyType superKeyType,
                           int peerTimeoutMs, boolean forceReadOnly) {
        // Preflight BEFORE spinning up any loops: the sender cannot exist without a
        // display (Robot screen capture). `-readonly` drops remote input, not
        // capture — the screen still has to be shared.
        if (!probeEnvironment()) {
            System.exit(1);
        }

        System.out.println("Voir sender starting...");

        SenderMemory memory = SenderMemory.getInstance();
        memory.getSuperKeyType().set(superKeyType);
        memory.getPeerTimeoutMs().set(Math.max(1, peerTimeoutMs));

        if (transport instanceof ClientTransport clientTransport) {
            // Reverse/NAT mode: the sender dials out instead of listening.
            clientTransport.connect();
        }

        ScreenHarvester harvester = new ScreenHarvester();
        Compressor compressor = new Compressor(workerThreads);
        CursorTracker cursorTracker = new CursorTracker();
        SenderConnection connection = new SenderConnection(transport, forceReadOnly);
        PeerWatchdog watchdog = new PeerWatchdog(transport);
        GcLoopRunner gc = new GcLoopRunner(5000);

        Thread transportThread = new Thread(((LoopRunner) transport)::run, "transport");
        Thread harvesterThread = new Thread(harvester::run, "screen-harvester");
        Thread compressorThread = new Thread(compressor::run, "compressor");
        Thread cursorThread = new Thread(cursorTracker::run, "cursor-tracker");
        Thread connectionThread = new Thread(connection::run, "sender-connection");
        Thread watchdogThread = new Thread(watchdog::run, "peer-watchdog");
        Thread gcThread = new Thread(gc::run, "gc");

        transportThread.setDaemon(true);
        harvesterThread.setDaemon(true);
        compressorThread.setDaemon(true);
        cursorThread.setDaemon(true);
        connectionThread.setDaemon(true);
        watchdogThread.setDaemon(true);
        gcThread.setDaemon(true);

        transportThread.start();
        harvesterThread.start();
        compressorThread.start();
        cursorThread.start();
        connectionThread.start();
        watchdogThread.start();
        gcThread.start();

        System.out.println("Sender running (peer timeout " + memory.getPeerTimeoutMs().get()
                + "ms). Press Ctrl+C to stop.");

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

    /**
     * Verifies the sender can actually share a screen: there is a display and a
     * {@link Robot} can be created for capture. Prints an actionable message to
     * stderr and returns false on the first failure.
     */
    static boolean probeEnvironment() {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.print(missingDisplayMessage());
            return false;
        }
        try {
            new Robot();
        } catch (AWTException e) {
            System.err.print(missingRobotMessage());
            return false;
        }
        return true;
    }

    /** The start-up error shown when there is no display to capture. */
    static String missingDisplayMessage() {
        return """
                ERROR: no display is available, so the sender cannot capture the screen.
                       The sender (-sender) shares this machine's screen and needs a graphical
                       session (X11/Wayland). Run it from a desktop session, not over a plain
                       ssh connection.
                """;
    }

    /** The start-up error shown when a Robot cannot be created for screen capture. */
    static String missingRobotMessage() {
        return """
                ERROR: the OS refused to create a screen-capture Robot (java.awt.AWTException).
                       Screen capture is required regardless of -readonly (which only drops
                       remote input). This usually means the display is locked, headless, or
                       the session lacks permission to capture it.
                """;
    }
}
