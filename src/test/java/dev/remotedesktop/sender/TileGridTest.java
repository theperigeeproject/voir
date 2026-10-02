package dev.remotedesktop.sender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TileGridTest {

    @Test
    void exactMultiple() {
        TileGrid grid = new TileGrid(512, 512, 256);
        assertEquals(2, grid.cols());
        assertEquals(2, grid.rows());
        assertEquals(4, grid.tileCount());
        assertTile(grid.tile(0), 0, 256, 0, 256);
        assertTile(grid.tile(1), 256, 512, 0, 256);
        assertTile(grid.tile(2), 0, 256, 256, 512);
        assertTile(grid.tile(3), 256, 512, 256, 512);
    }

    @Test
    void remainderTiles() {
        // 1920x1080 -> cols=8 (7*256=1792, remainder 128), rows=5 (4*256=1024, remainder 56)
        TileGrid grid = new TileGrid(1920, 1080, 256);
        assertEquals(8, grid.cols());
        assertEquals(5, grid.rows());
        assertEquals(40, grid.tileCount());
        // Last column tile is 128 wide.
        assertTile(grid.tile(7), 1792, 1920, 0, 256);
        // Last row tile is 56 tall.
        assertTile(grid.tile(32), 0, 256, 1024, 1080);
        // Bottom-right corner tile is 128x56.
        assertTile(grid.tile(39), 1792, 1920, 1024, 1080);
    }

    @Test
    void smallerThanTile() {
        TileGrid grid = new TileGrid(100, 50, 256);
        assertEquals(1, grid.cols());
        assertEquals(1, grid.rows());
        assertEquals(1, grid.tileCount());
        assertTile(grid.tile(0), 0, 100, 0, 50);
    }

    @Test
    void gridIsCoherent() {
        assertCoherent(1920, 1080);
        assertCoherent(100, 50);
        assertCoherent(256, 256);
        assertCoherent(257, 257);
        assertCoherent(10, 10);
    }

    private static void assertCoherent(int width, int height) {
        TileGrid grid = new TileGrid(width, height, 256);
        boolean[][] covered = new boolean[width][height];
        for (int i = 0; i < grid.tileCount(); i++) {
            TileGrid.Tile t = grid.tile(i);
            assertTrue(t.fromX < t.toX, "empty width");
            assertTrue(t.fromY < t.toY, "empty height");
            for (int y = t.fromY; y < t.toY; y++) {
                for (int x = t.fromX; x < t.toX; x++) {
                    assertFalse(covered[x][y], "overlap at " + x + "," + y);
                    covered[x][y] = true;
                }
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                assertTrue(covered[x][y], "gap at " + x + "," + y);
            }
        }
    }

    @Test
    void matches() {
        TileGrid grid = new TileGrid(100, 50, 256);
        assertTrue(grid.matches(100, 50));
        assertFalse(grid.matches(101, 50));
        assertFalse(grid.matches(100, 51));
    }

    @Test
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> new TileGrid(0, 10, 256));
        assertThrows(IllegalArgumentException.class, () -> new TileGrid(10, 0, 256));
        assertThrows(IllegalArgumentException.class, () -> new TileGrid(10, 10, 0));
    }

    private static void assertTile(TileGrid.Tile t, int fx, int tx, int fy, int ty) {
        assertEquals(fx, t.fromX);
        assertEquals(tx, t.toX);
        assertEquals(fy, t.fromY);
        assertEquals(ty, t.toY);
    }
}
