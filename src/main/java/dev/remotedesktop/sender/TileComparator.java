package dev.remotedesktop.sender;

import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

/**
 * Compares two {@link BufferedImage}s tile-by-tile using a shared worker pool,
 * producing a per-tile "changed" flag.
 *
 * <p>The number of tiles is fixed by the {@link TileGrid}; the pool may have
 * any number of threads, so tiles are submitted as jobs rather than being tied
 * one-to-one to threads.</p>
 *
 * <p>Comparison reads the raw pixel data buffer directly (int[] or byte[]) and
 * uses {@link Arrays#mismatch} — a vectorized memory compare — instead of the
 * per-pixel {@code getRGB}, which pays a color-model conversion on every pixel.
 * This is valid because the two frames share the same uncompressed layout.</p>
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

        int width = a.getWidth();
        DataBuffer dbA = a.getRaster().getDataBuffer();
        DataBuffer dbB = b.getRaster().getDataBuffer();

        TileComparer comparer;
        if (dbA instanceof DataBufferInt ia && dbB instanceof DataBufferInt ib) {
            int[] dataA = ia.getData();
            int[] dataB = ib.getData();
            comparer = tile -> compareTileInt(dataA, dataB, width, tile);
        } else if (dbA instanceof DataBufferByte ba && dbB instanceof DataBufferByte bb) {
            byte[] dataA = ba.getData();
            byte[] dataB = bb.getData();
            int bytesPerPixel = a.getRaster().getSampleModel().getNumBands();
            comparer = tile -> compareTileByte(dataA, dataB, width, bytesPerPixel, tile);
        } else {
            // Exotic layout: fall back to per-pixel getRGB.
            comparer = tile -> compareTileRgb(a, b, tile);
        }

        CountDownLatch done = new CountDownLatch(grid.tileCount());
        for (int i = 0; i < grid.tileCount(); i++) {
            final int idx = i;
            final TileGrid.Tile tile = grid.tile(i);
            pool.execute(() -> {
                try {
                    changed[idx] = comparer.changed(tile);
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

    @FunctionalInterface
    private interface TileComparer {
        boolean changed(TileGrid.Tile tile);
    }

    private static void markAll(boolean[] changed) {
        for (int i = 0; i < changed.length; i++) {
            changed[i] = true;
        }
    }

    /** Compares a tile row-by-row against raw int data (TYPE_INT_RGB / TYPE_INT_ARGB). */
    private static boolean compareTileInt(int[] a, int[] b, int width, TileGrid.Tile tile) {
        for (int y = tile.fromY; y < tile.toY; y++) {
            int start = y * width + tile.fromX;
            int end = start + tile.width();
            if (Arrays.mismatch(a, start, end, b, start, end) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Compares a tile row-by-row against raw byte data (e.g. TYPE_3BYTE_BGR). */
    private static boolean compareTileByte(byte[] a, byte[] b, int width, int bytesPerPixel,
                                           TileGrid.Tile tile) {
        for (int y = tile.fromY; y < tile.toY; y++) {
            int start = (y * width + tile.fromX) * bytesPerPixel;
            int end = start + tile.width() * bytesPerPixel;
            if (Arrays.mismatch(a, start, end, b, start, end) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Fallback per-pixel comparison via getRGB (exotic image layouts). */
    private static boolean compareTileRgb(BufferedImage a, BufferedImage b, TileGrid.Tile tile) {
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
