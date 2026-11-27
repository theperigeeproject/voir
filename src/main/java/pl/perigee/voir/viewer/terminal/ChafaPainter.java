package pl.perigee.voir.viewer.terminal;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Paints frames by shelling out to <a href="https://hpjansson.org/chafa/">chafa</a>.
 *
 * <p>chafa is chosen over a hand-written encoder because it already speaks both
 * formats we care about: {@code symbols} (ANSI/Unicode half-blocks, works
 * everywhere) and {@code sixel} (real pixels, needs a sixel terminal). It also
 * does the downscale and colour quantisation, which is the fiddly half.</p>
 *
 * <p>The whole composited screen is repainted every frame rather than addressing
 * individual tiles: the terminal has no cheap blit, and the dirty-tile savings
 * are already collected upstream (unchanged tiles are never decoded).</p>
 *
 * <p>The image is handed over as PNG. It is downscaled to a few hundred cells, so
 * a lossy intermediate would be invisible — but PNG keeps the dependency list at
 * zero and the cost is one encode per frame.</p>
 */
public final class ChafaPainter implements FramePainter {

    /** Format used when the terminal gives no hint. */
    public static final String DEFAULT_FORMAT = "symbols";

    private final String format;

    /**
     * @param format chafa {@code --format} value ({@code symbols}, {@code sixel},
     *               {@code kitty}, {@code iterm}); null/blank means auto-detect.
     */
    public ChafaPainter(String format) {
        this.format = (format == null || format.isBlank()) ? detectFormat() : format;
    }

    public String format() {
        return format;
    }

    @Override
    public String name() {
        return "chafa/" + format;
    }

    @Override
    public byte[] paint(BufferedImage image, int cols, int rows) throws IOException {
        if (cols < 1 || rows < 1) {
            throw new IOException("terminal grid too small: " + cols + "x" + rows);
        }

        List<String> command = new ArrayList<>(List.of(
                "chafa",
                "--format", format,
                "--size", cols + "x" + rows,
                "--animate", "off",
                "-"));

        Process process;
        try {
            process = new ProcessBuilder(command).start();
        } catch (IOException e) {
            throw new IOException("chafa is not installed or not on PATH", e);
        }

        // Feed stdin from a separate thread: a large PNG written inline can fill
        // the pipe buffer while chafa is still busy, which would deadlock.
        Thread feeder = new Thread(() -> {
            try (OutputStream in = process.getOutputStream()) {
                in.write(encodePng(image));
            } catch (IOException ignored) {
                // chafa exited early; the exit code below carries the reason.
            }
        }, "chafa-stdin");
        feeder.setDaemon(true);
        feeder.start();

        byte[] painted;
        String error;
        try {
            painted = process.getInputStream().readAllBytes();
            error = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroy();
            throw new IOException("interrupted while painting the frame", e);
        }

        if (process.exitValue() != 0) {
            process.destroy();
            throw new IOException("chafa exited with " + process.exitValue()
                    + (error.isBlank() ? "" : ": " + error.trim()));
        }
        return painted;
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream(1 << 16);
        if (!ImageIO.write(image, "png", png)) {
            throw new IOException("no PNG writer available");
        }
        return png.toByteArray();
    }

    /**
     * Picks a format from the environment. Only a weak hint is available before
     * trying, so this is deliberately conservative: sixel when the terminal says
     * so, otherwise the portable symbols path.
     */
    public static String detectFormat() {
        String override = System.getenv("VOIR_CHAFA_FORMAT");
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        String term = lower(System.getenv("TERM"));
        String colorterm = lower(System.getenv("COLORTERM"));
        String program = lower(System.getenv("TERM_PROGRAM"));
        if (term.contains("sixel") || colorterm.contains("sixel")) {
            return "sixel";
        }
        // Terminals with reliable sixel support.
        if (term.contains("mlterm") || term.contains("yaft") || term.contains("foot")
                || program.contains("wezterm") || program.contains("mintty")) {
            return "sixel";
        }
        return DEFAULT_FORMAT;
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(java.util.Locale.ROOT);
    }

    /** Whether chafa can be found on PATH (used for a friendly startup warning). */
    public static boolean isAvailable() {
        try {
            Process p = new ProcessBuilder("chafa", "--version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            p.waitFor();
            return p.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /** Reads a stream fully; kept for symmetry with the error path. */
    static byte[] readAll(InputStream in) throws IOException {
        return in.readAllBytes();
    }
}
