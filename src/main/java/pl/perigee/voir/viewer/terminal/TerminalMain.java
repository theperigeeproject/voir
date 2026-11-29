package pl.perigee.voir.viewer.terminal;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.TransportSource;
import pl.perigee.voir.viewer.ConnectableViewerConnection;
import pl.perigee.voir.viewer.Heartbeat;
import pl.perigee.voir.viewer.HostWatchdog;
import pl.perigee.voir.viewer.ImageDecoder;
import pl.perigee.voir.viewer.ViewerConnection;
import pl.perigee.voir.viewer.ViewerMemory;

/**
 * Read-only terminal viewer.
 *
 * <p>Same wire protocol, same connection classes, same liveness machinery as the
 * Swing viewer — only the output differs. It renders the composited screen with
 * chafa (ANSI symbols or sixel) into the alternate screen.</p>
 *
 * <p><strong>Read-only</strong> means no keystrokes and no mouse are ever
 * forwarded to the host. The viewer still sends streaming control ({@code AUTO},
 * {@code DUMP}) and {@code NOOP} heartbeats, because those keep the picture and
 * the liveness check alive; they are not input.</p>
 */
public final class TerminalMain {

    private TerminalMain() {
    }

    /**
     * Runs the viewer until the process is interrupted (Ctrl-C).
     *
     * @param chafaFormat chafa {@code --format} override, or null to auto-detect
     */
    public static void run(TransportSource transport, int peerTimeoutMs, String chafaFormat) {
        // Preflight BEFORE touching the terminal: running without a TTY paints
        // escape garbage into whatever stdout is, and a missing painter is a
        // start-up failure, not a per-frame one. Neither has an alt screen to
        // unwind yet.
        if (System.console() == null) {
            System.err.print(missingTerminalMessage());
            System.exit(1);
        }
        if (!ChafaPainter.isAvailable()) {
            System.err.print(missingChafaMessage());
            System.exit(1);
        }

        ViewerMemory memory = ViewerMemory.getInstance();
        memory.getPeerTimeoutMs().set(Math.max(1, peerTimeoutMs));

        TerminalSetup terminal = new TerminalSetup(System.out);
        terminal.enter();

        System.out.println("Voir terminal viewer starting...");

        ViewerConnection connection;
        if (transport instanceof ClientTransport clientTransport) {
            connection = new ConnectableViewerConnection(clientTransport);
            // Dial with the configured host/port immediately: there is no Connect
            // dialog in a terminal.
            clientTransport.connect();
        } else {
            connection = new ViewerConnection(transport);
        }

        FramePainter painter = new ChafaPainter(chafaFormat);
        ImageDecoder decoder = new ImageDecoder();
        Heartbeat heartbeat = new Heartbeat(connection);
        HostWatchdog watchdog = new HostWatchdog(transport);
        TerminalFrameRenderer renderer = new TerminalFrameRenderer(painter, terminal);

        start((LoopRunner) transport, "transport");
        start(connection, "viewer-connection");
        start(decoder, "image-decoder");
        start(heartbeat, "heartbeat");
        start(watchdog, "host-watchdog");
        start(renderer, "terminal-renderer");

        System.out.println("Voir terminal viewer running (" + painter.name() + "). Ctrl-C to quit.");

        // Park the main thread; the loops are daemons and Ctrl-C ends the process.
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The start-up error shown when the painter is not installed. */
    static String missingChafaMessage() {
        return """
                ERROR: chafa was not found on PATH, so frames cannot be painted.
                       The terminal viewer (-terminal) needs chafa; nothing else in Voir does.
                       Install it (e.g. `apt install chafa`), or drop -terminal to use the Swing viewer.
                """;
    }

    /** The start-up error shown when the viewer is not attached to a terminal. */
    static String missingTerminalMessage() {
        return """
                ERROR: the terminal viewer (-terminal) needs a real terminal (a TTY).
                       stdout here is not a terminal (e.g. piped, or ssh without -t), so
                       frames would paint escape garbage. Attach a TTY, or drop -terminal
                       to use the Swing viewer.
                """;
    }

    private static void start(LoopRunner runner, String name) {
        Thread thread = new Thread(runner::run, name);
        thread.setDaemon(true);
        thread.start();
    }
}
