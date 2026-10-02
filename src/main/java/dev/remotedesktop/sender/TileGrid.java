package dev.remotedesktop.sender;

/**
 * Divides an image into a uniform grid of tiles (default 256x256), with the
 * last column and row holding the remainder.
 *
 * <p>The grid is immutable and computed once per resolution; it is shared by
 * comparison, compression, and transmission so all three agree on the same
 * tile geometry.</p>
 */
public final class TileGrid {

    /** Default tile edge length in pixels. */
    public static final int DEFAULT_TILE_SIZE = 256;

    private final int width;
    private final int height;
    private final int tileSize;
    private final int cols;
    private final int rows;
    private final Tile[] tiles;

    public TileGrid(int width, int height) {
        this(width, height, DEFAULT_TILE_SIZE);
    }

    public TileGrid(int width, int height, int tileSize) {
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException(
                    "resolution must be positive, got " + width + "x" + height);
        }
        if (tileSize < 1) {
            throw new IllegalArgumentException("tileSize must be >= 1, got " + tileSize);
        }
        this.width = width;
        this.height = height;
        this.tileSize = tileSize;
        this.cols = (width + tileSize - 1) / tileSize;
        this.rows = (height + tileSize - 1) / tileSize;
        this.tiles = new Tile[cols * rows];
        int idx = 0;
        for (int r = 0; r < rows; r++) {
            int fromY = r * tileSize;
            int toY = Math.min((r + 1) * tileSize, height);
            for (int c = 0; c < cols; c++) {
                int fromX = c * tileSize;
                int toX = Math.min((c + 1) * tileSize, width);
                tiles[idx++] = new Tile(fromX, toX, fromY, toY);
            }
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int tileSize() {
        return tileSize;
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    public int tileCount() {
        return tiles.length;
    }

    public Tile tile(int index) {
        return tiles[index];
    }

    /** Whether this grid matches the given resolution. */
    public boolean matches(int width, int height) {
        return this.width == width && this.height == height;
    }

    /** Axis-aligned tile rectangle. */
    public static final class Tile {
        public final int fromX;
        public final int toX;
        public final int fromY;
        public final int toY;

        Tile(int fromX, int toX, int fromY, int toY) {
            this.fromX = fromX;
            this.toX = toX;
            this.fromY = fromY;
            this.toY = toY;
        }

        public int width() {
            return toX - fromX;
        }

        public int height() {
            return toY - fromY;
        }
    }
}
