package dev.remotedesktop.protocol;

/**
 * The canonical set of tile edge lengths (in pixels) supported by the wire
 * protocol.
 *
 * <p>The sender only accepts a {@code SETTILE} command whose size is one of
 * these values; the viewer's menu enumerates the same set. Keeping the list in
 * one place guarantees both sides agree on what a valid tile size is.</p>
 */
public enum TileSize {

    T16(16),
    T32(32),
    T64(64),
    T128(128),
    T256(256),
    T512(512);

    /** The default tile edge length. */
    public static final TileSize DEFAULT = T256;

    private final int size;

    TileSize(int size) {
        this.size = size;
    }

    /** The edge length in pixels. */
    public int size() {
        return size;
    }

    /** The {@link TileSize} matching {@code size}, or {@code null} if unsupported. */
    public static TileSize fromSize(int size) {
        for (TileSize t : values()) {
            if (t.size == size) {
                return t;
            }
        }
        return null;
    }

    /** Whether {@code size} is one of the supported tile edge lengths. */
    public static boolean isValid(int size) {
        return fromSize(size) != null;
    }
}
