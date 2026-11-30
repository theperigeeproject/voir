package pl.perigee.voir.viewer;

import java.util.LinkedList;
import java.util.List;

/**
 * Fixed-size rolling window of {@link UpdateStats} samples.
 *
 * <p>Maintains a running sum so the per-field average is O(1) per update rather
 * than re-summing the whole window. Each {@link #update} rotates the newest
 * sample to the head and evicts the oldest contribution from the running total,
 * then re-derives the averages as {@code total / size}.</p>
 *
 * <p><strong>Not thread-safe</strong> and not synchronised: it is intended to
 * be driven from a single thread (the status-bar refresh timer).</p>
 */
public final class UpdateHistory {

    private final int size;
    private final List<UpdateStats> list = new LinkedList<>();
    private final UpdateStats total = new UpdateStats();
    private final UpdateStats results = new UpdateStats();

    /**
     * @param size the window length in samples; must be at least 1
     */
    public UpdateHistory(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size must be >= 1");
        }
        this.size = size;
        for (int i = 0; i < size; i++) {
            list.add(new UpdateStats());
        }
    }

    /** The running per-field average over the window (total / size). */
    public UpdateStats getResult() {
        return results;
    }

    /**
     * The raw sample buffer, newest first ({@code index 0} is the most recent).
     * Exposed so a renderer can plot the history. Not a copy and not
     * thread-safe — same contract as the rest of this class.
     */
    public List<UpdateStats> getSamples() {
        return list;
    }

    /**
     * Rotates a sample into the window.
     *
     * <p>Evicts the oldest sample's contribution from the running total, folds
     * the new values into that slot, re-adds it, then re-derives the averages.
     * The timestamp is stamped with the current wall-clock millis on the way
     * in — it is never averaged.</p>
     */
    public void update(UpdateStats newUpdate) {
        UpdateStats subject = list.get(list.size() - 1);

        // Evict the oldest sample from the running sum.
        subtract(total, subject);

        // Fold the new values into the soon-to-be-head slot.
        assign(subject, newUpdate);

        // Re-add the refreshed subject to the running sum.
        add(total, subject);

        // Rotate: move subject from tail to head, stamp its timestamp.
        list.remove(list.size() - 1);
        subject.timestamp = System.currentTimeMillis();
        list.add(0, subject);

        // Re-derive the per-field averages.
        divide(results, total, size);
    }

    /** target -= source, for every metric field (timestamp excluded). */
    private static void subtract(UpdateStats target, UpdateStats source) {
        target.updateMs -= source.updateMs;
        target.updateFps -= source.updateFps;
        target.updatedTileCount -= source.updatedTileCount;
        target.updatedTilesPerSec -= source.updatedTilesPerSec;
        target.maxTiles -= source.maxTiles;
        target.trafficPerUpdate -= source.trafficPerUpdate;
        target.trafficPerSec -= source.trafficPerSec;
        target.trafficPerTile -= source.trafficPerTile;
    }

    /** target = source, for every metric field (timestamp excluded). */
    private static void assign(UpdateStats target, UpdateStats source) {
        target.updateMs = source.updateMs;
        target.updateFps = source.updateFps;
        target.updatedTileCount = source.updatedTileCount;
        target.updatedTilesPerSec = source.updatedTilesPerSec;
        target.maxTiles = source.maxTiles;
        target.trafficPerUpdate = source.trafficPerUpdate;
        target.trafficPerSec = source.trafficPerSec;
        target.trafficPerTile = source.trafficPerTile;
    }

    /** target += source, for every metric field (timestamp excluded). */
    private static void add(UpdateStats target, UpdateStats source) {
        target.updateMs += source.updateMs;
        target.updateFps += source.updateFps;
        target.updatedTileCount += source.updatedTileCount;
        target.updatedTilesPerSec += source.updatedTilesPerSec;
        target.maxTiles += source.maxTiles;
        target.trafficPerUpdate += source.trafficPerUpdate;
        target.trafficPerSec += source.trafficPerSec;
        target.trafficPerTile += source.trafficPerTile;
    }

    /** target = source / divisor, for every metric field (timestamp excluded). */
    private static void divide(UpdateStats target, UpdateStats source, int divisor) {
        target.updateMs = source.updateMs / divisor;
        target.updateFps = source.updateFps / divisor;
        target.updatedTileCount = source.updatedTileCount / divisor;
        target.updatedTilesPerSec = source.updatedTilesPerSec / divisor;
        target.maxTiles = source.maxTiles / divisor;
        target.trafficPerUpdate = source.trafficPerUpdate / divisor;
        target.trafficPerSec = source.trafficPerSec / divisor;
        target.trafficPerTile = source.trafficPerTile / divisor;
    }
}
