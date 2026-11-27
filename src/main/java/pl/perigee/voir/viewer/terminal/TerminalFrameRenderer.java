package pl.perigee.voir.viewer.terminal;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.viewer.ViewerMemory;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.function.Supplier;

/**
 * Repaints the terminal whenever a new frame has been composed.
 *
 * <p>Read-only by design: it reads {@link ViewerMemory#getComposedImage()} and
 * writes bytes, nothing else. No keyboard, no mouse, nothing that could reach the
 * host's input queue.</p>
 *
 * <p>It repaints on frame-version change only, so an idle desktop costs nothing.
 * The dirty-tile protocol still pays off upstream: unchanged tiles are never
 * decoded by {@code ImageDecoder}, so the composed image carries only real
 * changes.</p>
 */
public final class TerminalFrameRenderer extends LoopRunner {

    /** The last row is reserved for the status line. */
    private static final int STATUS_ROWS = 1;

    private final ViewerMemory memory = ViewerMemory.getInstance();
    private final FramePainter painter;
    private final TerminalSetup terminal;
    private final Supplier<int[]> sizeSource;

    private long lastFrameVersion = -1;
    private int lastCols = -1;
    private int lastRows = -1;
    private long lastSizeCheckMs = 0;

    /** Last paint failure, shown in the status line. Null when healthy. */
    private volatile String lastPaintError;

    public TerminalFrameRenderer(FramePainter painter, TerminalSetup terminal) {
        this(painter, terminal, TerminalSetup::size);
    }

    /**
     * @param sizeSource terminal grid provider; injectable so tests do not need a
     *                   tty. Returns {@code {cols, rows}}.
     */
    public TerminalFrameRenderer(FramePainter painter, TerminalSetup terminal,
                                 Supplier<int[]> sizeSource) {
        super("terminal-renderer", 100);
        this.painter = painter;
        this.terminal = terminal;
        this.sizeSource = sizeSource;
    }

    @Override
    protected void tick() {
        long version = memory.getFrameVersion().get();
        if (version == lastFrameVersion) {
            return;
        }

        BufferedImage image = memory.getComposedImage().get();
        if (image == null) {
            return;
        }

        int[] size = terminalSize();
        int cols = size[0];
        int rows = Math.max(1, size[1] - STATUS_ROWS);

        byte[] painted;
        try {
            painted = painter.paint(image, cols, rows);
            lastPaintError = null;
        } catch (IOException e) {
            // Drop this frame rather than retrying it: the next frame supersedes it
            // anyway, and retrying every tick would spam a broken terminal. The
            // error is counted by LoopRunner.
            //
            // NOTE: a *missing* chafa never reaches here — TerminalMain preflights it
            // and exits before the terminal is set up. What lands here is a genuine
            // transient: chafa dying mid-session, a corrupt image, a full disk.
            lastFrameVersion = version;
            // stderr is inside the alt screen, so a stack trace there is invisible:
            // the next repaint wipes it. Surface the reason in the status line.
            lastPaintError = e.getMessage();
            terminal.statusLine(rows, statusText(image, cols, rows));
            throw new IllegalStateException("frame paint failed: " + e.getMessage(), e);
        }

        if (cols != lastCols) {
            // A resize invalidates the whole screen; clear it before repainting.
            terminal.home();
            lastCols = cols;
            lastRows = size[1];
        }
        terminal.home();
        terminal.write(painted);
        terminal.statusLine(rows, statusText(image, cols, rows));
        lastFrameVersion = version;
    }

    /** Re-queries the grid at most once a second (stty is a process spawn). */
    private int[] terminalSize() {
        long now = System.currentTimeMillis();
        if (lastRows > 0 && now - lastSizeCheckMs < 1000) {
            return new int[]{lastCols, lastRows};
        }
        lastSizeCheckMs = now;
        int[] size = sizeSource.get();
        if (size == null || size.length != 2 || size[0] < 1 || size[1] < 1) {
            return new int[]{80, 24};
        }
        return size;
    }

    private String statusText(BufferedImage image, int cols, int rows) {
        String base = String.format(" Voir %dx%d | %dx%d cells | %s | READ-ONLY | Ctrl-C to quit",
                image.getWidth(), image.getHeight(), cols, rows, painter.name());
        String error = lastPaintError;
        if (error != null) {
            return " PAINT FAILED: " + error + " | " + painter.name() + " | try -chafaFormat symbols";
        }
        return base;
    }

    /** The last paint error, for tests and diagnostics. Null when painting works. */
    public String lastPaintError() {
        return lastPaintError;
    }

    /** Forces a repaint on the next tick (used after a reconnect). */
    public void invalidate() {
        lastFrameVersion = -1;
    }
}
