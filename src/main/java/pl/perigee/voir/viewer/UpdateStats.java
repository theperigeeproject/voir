package pl.perigee.voir.viewer;

/**
 * A single update sample: one refresh-tick's worth of metrics.
 *
 * <p>Plain data holder with public fields, all zero-initialised.
 * {@code timestamp} is a wall-clock millis stamp; the rest are measured
 * values. No logic lives here.</p>
 */
public final class UpdateStats {

    /** Wall-clock millis when this sample was recorded. */
    public long timestamp;

    /** Frame interval in milliseconds. */
    public int updateMs;

    /** Frames per second. */
    public float updateFps;

    /** Frames observed in this update window. */
    public int updateFrameCount;

    /** Tiles per second (updated tiles x fps). */
    public int updateTilesPerSec;

    /** Max tile count seen (updated tiles in the latest frame). */
    public int updateMaxTiles;

    /** Traffic per update, in bytes. */
    public float trafficPerUpdate;

    /** Traffic per second, in bytes. */
    public float trafficPerSec;

    /** Traffic per tile, in bytes. */
    public float trafficPerTile;
}
