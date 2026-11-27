package pl.perigee.voir.viewer.terminal;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * Turns one composited screen image into terminal bytes.
 *
 * <p>An interface purely so tests can drive {@link TerminalFrameRenderer} without
 * chafa installed — the renderer is a scheduling concern, the painting is not.</p>
 */
public interface FramePainter {

    /** Paints {@code image} into a {@code cols x rows} character grid. */
    byte[] paint(BufferedImage image, int cols, int rows) throws IOException;

    /** Short label for the status line, e.g. {@code chafa/symbols}. */
    String name();
}
