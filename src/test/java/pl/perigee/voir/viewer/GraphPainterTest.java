package pl.perigee.voir.viewer;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the minimal graph painter: black fill, white 2px frame, and tolerance
 * of empty / degenerate data. Runs headless (a {@code BufferedImage} graphics
 * context needs no display).
 */
class GraphPainterTest {

    @Test
    void paintsBlackFillAndWhiteFrame() {
        BufferedImage img = new BufferedImage(120, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        GraphPainter.paint(g, new Rectangle(0, 0, 100, 50), Color.GREEN, List.of(0f, 0f, 0f));
        g.dispose();

        assertEquals(0xFFFFFFFF, img.getRGB(1, 1), "frame pixel is white");
        assertEquals(0xFF000000, img.getRGB(3, 3), "interior is black fill");
    }

    @Test
    void toleratesEmptyData() {
        BufferedImage img = new BufferedImage(120, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        GraphPainter.paint(g, new Rectangle(0, 0, 100, 50), Color.GREEN, List.of());
        g.dispose();

        assertEquals(0xFFFFFFFF, img.getRGB(1, 1), "frame still drawn with no data");
    }
}
