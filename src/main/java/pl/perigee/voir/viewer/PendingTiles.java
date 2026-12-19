package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.Message;
import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiles received but not yet decoded, at most one per area.
 *
 * <p>Tiles may arrive faster than they can be decoded. A tile that arrives while
 * an older version of the same area is still waiting replaces it, so about one
 * screen of tiles waits at most, however far the connection outruns the decoder
 * (TDD-0031, NFR-0010).</p>
 */
public final class PendingTiles {

    private final Map<Rectangle, Message.SubImage> tiles = new LinkedHashMap<>();

    /** Adds a tile, replacing a waiting older version of the same area. */
    public synchronized void add(Message.SubImage tile) {
        Rectangle area = new Rectangle(tile.x(), tile.y(), tile.w(), tile.h());
        // Re-insert at the end: tiles of different sizes may overlap, so the
        // order of arrival matters.
        tiles.remove(area);
        tiles.put(area, tile);
    }

    /** Removes and returns every waiting tile, in order of arrival. */
    public synchronized List<Message.SubImage> drain() {
        List<Message.SubImage> drained = List.copyOf(tiles.values());
        tiles.clear();
        return drained;
    }

    public synchronized int size() {
        return tiles.size();
    }

    public synchronized boolean isEmpty() {
        return tiles.isEmpty();
    }

    public synchronized void clear() {
        tiles.clear();
    }
}
