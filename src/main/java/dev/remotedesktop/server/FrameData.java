package dev.remotedesktop.server;

/**
 * Immutable snapshot of one compressed frame, published atomically by the
 * {@link Compressor} and consumed by the {@link ConnectionHandler}.
 *
 * <p>Bundling the buffers, per-tile types, and changed flags into a single
 * object prevents the transmitter from observing a torn frame (where the
 * buffers and changed flags come from different compression passes).</p>
 */
public final class FrameData {

    /** Per-tile encoded bytes (row-major). */
    public final byte[][] buffers;

    /** Per-tile concrete wire type ({@code TYPE_JPG} or {@code TYPE_PNG}). */
    public final int[] types;

    /** Per-tile changed flag: true = changed, false = unchanged. */
    public final boolean[] changed;

    /** Tile grid dimensions. */
    public final int cols;
    public final int rows;

    /** Scaled output image dimensions. */
    public final int width;
    public final int height;

    /** Tile edge length in pixels. */
    public final int tileSize;

    public FrameData(byte[][] buffers, int[] types, boolean[] changed,
                     int cols, int rows, int width, int height, int tileSize) {
        this.buffers = buffers;
        this.types = types;
        this.changed = changed;
        this.cols = cols;
        this.rows = rows;
        this.width = width;
        this.height = height;
        this.tileSize = tileSize;
    }
}
