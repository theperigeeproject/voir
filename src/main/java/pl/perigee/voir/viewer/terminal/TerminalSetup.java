package pl.perigee.voir.viewer.terminal;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Terminal lifecycle: alt-screen, cursor home, size query.
 *
 * <p>Deliberately does <em>not</em> set raw mode. This viewer is read-only — it
 * never reads stdin — so the terminal can stay cooked and Ctrl-C keeps working.
 * Raw mode would only be needed to capture keystrokes for forwarding.</p>
 */
public final class TerminalSetup {

    private static final String ALT_SCREEN_ON = "\033[?1049h";
    private static final String ALT_SCREEN_OFF = "\033[?1049l";
    private static final String CLEAR = "\033[H\033[2J";
    private static final String HIDE_CURSOR = "\033[?25l";
    private static final String SHOW_CURSOR = "\033[?25h";

    /** Fallback grid when neither {@code stty} nor the environment answers. */
    private static final int FALLBACK_COLS = 80;
    private static final int FALLBACK_ROWS = 24;

    private final OutputStream out;

    public TerminalSetup(OutputStream out) {
        this.out = out;
    }

    /** Enters the alt screen and arranges to restore the terminal on exit. */
    public void enter() {
        write(ALT_SCREEN_ON + HIDE_CURSOR + CLEAR);
        Runtime.getRuntime().addShutdownHook(new Thread(this::leave, "terminal-restore"));
    }

    /** Leaves the alt screen and restores the cursor. Safe to call twice. */
    public void leave() {
        write(SHOW_CURSOR + ALT_SCREEN_OFF);
    }

    /** Moves the cursor to the top-left of the alt screen. */
    public void home() {
        write(HOME);
    }

    /** Moves the cursor to a 0-based row and clears that line. */
    public void statusLine(int row, String text) {
        write("\033[" + (row + 1) + ";1H" + text + "\033[K");
    }

    /** Writes raw terminal bytes (escape sequences included) and flushes. */
    public void write(byte[] bytes) {
        try {
            out.write(bytes);
            out.flush();
        } catch (IOException ignored) {
            // A closed stdout means the terminal is gone; nothing to do.
        }
    }

    private void write(String text) {
        write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static final String HOME = "\033[H";

    /**
     * The current terminal grid as {@code {cols, rows}}.
     *
     * <p>Asks {@code stty size} first (it is the only reliable answer and it
     * follows resizes), then falls back to {@code COLUMNS}/{@code LINES}, then to
     * 80x24. Never throws.</p>
     */
    public static int[] size() {
        int[] fromStty = sizeFromStty();
        if (fromStty != null) {
            return fromStty;
        }
        int cols = parseInt(System.getenv("COLUMNS"), FALLBACK_COLS);
        int rows = parseInt(System.getenv("LINES"), FALLBACK_ROWS);
        return new int[]{Math.max(1, cols), Math.max(1, rows)};
    }

    private static int[] sizeFromStty() {
        // stty reads the terminal from STDIN. A plain ProcessBuilder gives the child
        // a pipe, so `stty size` fails and the caller silently falls back to 80x24.
        // Redirect its stdin from /dev/tty instead.
        Process process = null;
        try {
            process = new ProcessBuilder("sh", "-c", "stty size < /dev/tty")
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(),
                    java.nio.charset.StandardCharsets.US_ASCII).trim();
            process.waitFor();
            String[] parts = output.split("\\s+");
            if (parts.length != 2) {
                return null;
            }
            int rows = Integer.parseInt(parts[0]);
            int cols = Integer.parseInt(parts[1]);
            if (rows < 1 || cols < 1) {
                return null;
            }
            return new int[]{cols, rows};
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | NumberFormatException e) {
            return null;
        } finally {
            if (process != null && process.isAlive()) {
                process.destroy();
            }
        }
    }

    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
