package dev.remotedesktop.server;

import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

/**
 * Compares two {@link BufferedImage}s tile-by-tile using a shared worker pool,
 * producing a per-tile "changed" flag.
 *
 * <p>The number of tiles is fixed by the {@link TileGrid}; the pool may have
 * any number of threads, so tiles are submitted as jobs rather than being tied
 * one-to-one to threads.</p>
 */
public final class TileComparator {

    private final TileGrid grid;
    private final ExecutorService pool;

    public TileComparator(TileGrid grid, ExecutorService pool) {
        this.grid = grid;
        this.pool = pool;
    }

    /**
     * Compares the two images and returns a per-tile flag: {@code true} when
     * the tile's pixels differ, {@code false} when they are identical.
     */
    public boolean[] compare(BufferedImage a, BufferedImage b) {
        boolean[] changed = new boolean[grid.tileCount()];
        if (a == b) {
            return changed;
        }
        if (a == null || b == null) {
            markAll(changed);
            return changed;
        }
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            markAll(changed);
            return changed;
        }

        CountDownLatch done = new CountDownLatch(grid.tileCount());
        for (int i = 0; i < grid.tileCount(); i++) {
            final int idx = i;
            final TileGrid.Tile tile = grid.tile(i);
            pool.execute(() -> {
                try {
                    changed[idx] = compareTile(a, b, tile);
                } finally {
                    done.countDown();
                }
            });
        }
        try {
            done.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            markAll(changed);
        }
        return changed;
    }

    private static void markAll(boolean[] changed) {
        for (int i = 0; i < changed.length; i++) {
            changed[i] = true;
        }
    }

    private static boolean compareTile(BufferedImage a, BufferedImage b, TileGrid.Tile tile) {
        for (int y = tile.fromY; y < tile.toY; y++) {
            for (int x = tile.fromX; x < tile.toX; x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }
}
