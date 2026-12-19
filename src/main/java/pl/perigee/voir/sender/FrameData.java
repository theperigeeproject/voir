package pl.perigee.voir.sender;

/**
 * Immutable snapshot of one compressed frame, published atomically by the
 * {@link Compressor} and consumed by the {@link SenderConnection}.
 *
 * <p>Bundling the buffers, per-tile types, and generations into a single
 * object prevents the transmitter from observing a torn frame (where the
 * buffers and generations come from different compression passes).</p>
 */
public final class FrameData {

    /** Per-tile encoded bytes (row-major). */
    public final byte[][] buffers;

    /** Per-tile concrete wire type ({@code TYPE_JPG} or {@code TYPE_PNG}). */
    public final int[] types;

    /** Generation of this frame; increases with every publication. */
    public final long generation;

    /**
     * Generation in which each tile last changed. A tile is dirty for a viewer
     * that last received generation {@code g} when its value is greater than
     * {@code g}, however many frames were superseded in between.
     */
    public final long[] tileGenerations;

    /** Tile grid dimensions. */
    public final int cols;
    public final int rows;

    /** Scaled output image dimensions. */
    public final int width;
    public final int height;

    /** Tile edge length in pixels. */
    public final int tileSize;

    public FrameData(byte[][] buffers, int[] types, long generation, long[] tileGenerations,
                     int cols, int rows, int width, int height, int tileSize) {
        this.buffers = buffers;
        this.types = types;
        this.generation = generation;
        this.tileGenerations = tileGenerations;
        this.cols = cols;
        this.rows = rows;
        this.width = width;
        this.height = height;
        this.tileSize = tileSize;
    }
}
