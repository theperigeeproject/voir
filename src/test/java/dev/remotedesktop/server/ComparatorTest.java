package dev.remotedesktop.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class ComparatorTest {

    private final BufferedImageComparator sequential = new BufferedImageComparator();
    private final ParallelComparator parallel = new ParallelComparator();

    @Test
    void identicalReference() {
        BufferedImage img = image(10, 10);
        assertEquals(0, sequential.compare(img, img));
        assertEquals(0, parallel.compare(img, img));
    }

    @Test
    void identicalCopies() {
        BufferedImage a = image(10, 10);
        BufferedImage b = image(10, 10);
        assertEquals(0, sequential.compare(a, b));
        assertEquals(0, parallel.compare(a, b));
    }

    @Test
    void nullHandling() {
        BufferedImage img = image(10, 10);
        assertEquals(-1, sequential.compare(null, img));
        assertEquals(-1, sequential.compare(img, null));
        assertEquals(-1, parallel.compare(null, img));
        assertEquals(-1, parallel.compare(img, null));
    }

    @Test
    void differentDimensions() {
        BufferedImage a = image(10, 10);
        BufferedImage b = image(10, 11);
        assertEquals(-1, sequential.compare(a, b));
        assertEquals(-1, parallel.compare(a, b));
    }

    @Test
    void cornerPixelsDiffer() {
        // Top-left
        assertDiffer(0, 0);
        // Top-right
        assertDiffer(9, 0);
        // Bottom-left
        assertDiffer(0, 9);
        // Bottom-right
        assertDiffer(9, 9);
    }

    @Test
    void centralPixelsEvenResolution() {
        // 10x10: central pixels around (4,4)-(5,5)
        assertDiffer(4, 4);
        assertDiffer(5, 5);
        assertDiffer(4, 5);
        assertDiffer(5, 4);
    }

    @Test
    void centralPixelsOddResolution() {
        // 11x11: central pixel (5,5)
        assertDiffer(5, 5);
    }

    @Test
    void multipleDirtyPlaces() {
        BufferedImage a = image(10, 10);
        BufferedImage b = image(10, 10);
        b.setRGB(1, 1, 0xFF000000);
        b.setRGB(8, 8, 0xFFFFFFFF);
        assertEquals(-1, sequential.compare(a, b));
        assertEquals(-1, parallel.compare(a, b));
    }

    @Test
    void oddResolutionBandBoundaries() {
        // 11x11 exercises the band split (11/4 = 2,2,2,5 rows).
        BufferedImage a = image(11, 11);
        BufferedImage b = image(11, 11);
        // A pixel in each band.
        b.setRGB(0, 0, 0xFF000000);   // band 0
        b.setRGB(0, 3, 0xFF000000);   // band 1
        b.setRGB(0, 6, 0xFF000000);   // band 2
        b.setRGB(0, 9, 0xFF000000);   // band 3
        assertEquals(-1, parallel.compare(a, b));
    }

    private void assertDiffer(int x, int y) {
        BufferedImage a = image(10, 10);
        BufferedImage b = image(10, 10);
        b.setRGB(x, y, 0xFF000000);
        assertEquals(-1, sequential.compare(a, b), "sequential differ at (" + x + "," + y + ")");
        assertEquals(-1, parallel.compare(a, b), "parallel differ at (" + x + "," + y + ")");
    }

    private static BufferedImage image(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, y, 0xFF808080);
            }
        }
        return img;
    }
}
