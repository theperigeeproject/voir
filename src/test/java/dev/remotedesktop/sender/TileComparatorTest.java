package dev.remotedesktop.sender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class TileComparatorTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    @Test
    void identicalImagesAllUnchanged() {
        TileGrid grid = new TileGrid(512, 512, 256);
        TileComparator cmp = new TileComparator(grid, pool);
        BufferedImage a = image(512, 512);
        BufferedImage b = image(512, 512);
        boolean[] changed = cmp.compare(a, b);
        assertEquals(4, changed.length);
        for (boolean c : changed) {
            assertFalse(c);
        }
    }

    @Test
    void singlePixelChangeLocalizesToOneTile() {
        TileGrid grid = new TileGrid(512, 512, 256);
        TileComparator cmp = new TileComparator(grid, pool);
        BufferedImage a = image(512, 512);
        BufferedImage b = image(512, 512);
        b.setRGB(300, 300, 0xFF000000); // in tile (1,1) = index 3
        boolean[] changed = cmp.compare(a, b);
        assertTrue(changed[3]);
        assertFalse(changed[0]);
        assertFalse(changed[1]);
        assertFalse(changed[2]);
    }

    @Test
    void agreesWithSequentialOracle() {
        BufferedImageComparator oracle = new BufferedImageComparator();
        TileGrid grid = new TileGrid(1920, 1080, 256);
        TileComparator cmp = new TileComparator(grid, pool);
        BufferedImage a = image(1920, 1080);
        BufferedImage b = image(1920, 1080);

        boolean[] changed = cmp.compare(a, b);
        assertEquals(0, oracle.compare(a, b));
        for (boolean c : changed) {
            assertFalse(c);
        }

        b.setRGB(1000, 500, 0xFF000000);
        changed = cmp.compare(a, b);
        assertEquals(-1, oracle.compare(a, b));
        int changedCount = 0;
        for (boolean c : changed) {
            if (c) {
                changedCount++;
            }
        }
        assertEquals(1, changedCount);
    }

    @Test
    void nullAndDimensionMismatchAllChanged() {
        TileGrid grid = new TileGrid(256, 256, 256);
        TileComparator cmp = new TileComparator(grid, pool);
        BufferedImage a = image(256, 256);

        boolean[] changed = cmp.compare(a, null);
        assertTrue(changed[0]);

        BufferedImage wrong = image(512, 512);
        changed = cmp.compare(a, wrong);
        assertTrue(changed[0]);
    }

    @Test
    void byteLayoutAgreesWithSequentialOracle() {
        BufferedImageComparator oracle = new BufferedImageComparator();
        TileGrid grid = new TileGrid(512, 512, 256);
        TileComparator cmp = new TileComparator(grid, pool);
        BufferedImage a = image(512, 512, BufferedImage.TYPE_3BYTE_BGR);
        BufferedImage b = image(512, 512, BufferedImage.TYPE_3BYTE_BGR);

        boolean[] changed = cmp.compare(a, b);
        assertEquals(0, oracle.compare(a, b));
        for (boolean c : changed) {
            assertFalse(c);
        }

        b.setRGB(300, 300, 0xFF000000); // tile (1,1) = index 3
        changed = cmp.compare(a, b);
        assertEquals(-1, oracle.compare(a, b));
        assertTrue(changed[3]);
        assertFalse(changed[0]);
        assertFalse(changed[1]);
        assertFalse(changed[2]);
    }

    private static BufferedImage image(int w, int h) {
        return image(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static BufferedImage image(int w, int h, int type) {
        BufferedImage img = new BufferedImage(w, h, type);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, y, 0xFF808080);
            }
        }
        return img;
    }
}
