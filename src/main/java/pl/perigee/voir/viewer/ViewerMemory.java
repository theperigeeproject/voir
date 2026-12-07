package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.Command;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.Protocol;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Singleton holding the viewer-side received image state.
 *
 * <p>The host streams tiles (changed tiles only); the viewer accumulates
 * them into a persistent canvas so unchanged tiles retain their previous
 * pixels. A frame-boundary counter ({@code FRM}) lets the decoder publish a
 * complete frame, or paint tiles incrementally as they arrive.</p>
 */
public final class ViewerMemory {

    private static final ViewerMemory INSTANCE = new ViewerMemory();

    /** Displayed desktop image resolution (from {@code DSP}). */
    private final AtomicInteger displayWidth = new AtomicInteger(0);
    private final AtomicInteger displayHeight = new AtomicInteger(0);

    /** Native screen resolution (from {@code RES}). */
    private final AtomicInteger nativeWidth = new AtomicInteger(0);
    private final AtomicInteger nativeHeight = new AtomicInteger(0);

    /** Incremented on each {@code FRM} (frame boundary) message. */
    private final AtomicInteger frameVersion = new AtomicInteger(0);

    /** Tiles received so far in the current frame (reset on {@code FRM}). */
    private final AtomicInteger tilesInFrame = new AtomicInteger(0);

    /** Tile count of the most recently completed frame (set on {@code FRM}). */
    private final AtomicInteger lastFrameTiles = new AtomicInteger(0);

    /** Total tile grid size of the most recently completed frame (set on {@code FRM}). */
    private final AtomicInteger lastFrameTotalTiles = new AtomicInteger(0);

    /** Total tile data bytes in the most recently completed frame (set on {@code FRM}). */
    private final AtomicLong lastFrameBytes = new AtomicLong(0);

    /**
     * Mirrored sender settings. The sender does not broadcast these (only
     * {@code TILE}/{@code RES}/{@code DSP} arrive unsolicited), so the viewer
     * records the last value it requested via the Settings menu. Defaults match
     * the sender's own defaults.
     */
    private final AtomicReference<Command.Codec> codec = new AtomicReference<>(Command.Codec.JPG);
    private final AtomicInteger workerThreads =
            new AtomicInteger(Runtime.getRuntime().availableProcessors());
    private final AtomicInteger compressionQuality = new AtomicInteger(70);
    private final AtomicInteger harvestIntervalMs = new AtomicInteger(Protocol.DEFAULT_HARVEST_INTERVAL_MS);
    private final AtomicInteger compressionIntervalMs = new AtomicInteger(Protocol.DEFAULT_COMPRESSION_INTERVAL_MS);
    private final AtomicInteger cursorIntervalMs = new AtomicInteger(Protocol.DEFAULT_CURSOR_INTERVAL_MS);
    private final AtomicInteger sendIntervalMs = new AtomicInteger(Protocol.DEFAULT_SEND_INTERVAL_MS);

    /** Display mode: true = paint tiles as they arrive, false = wait for a full frame. */
    private final AtomicBoolean incrementalPaint = new AtomicBoolean(false);

    /** Toggle: draw the rolling stats overlay directly on the canvas. */
    private final AtomicBoolean showStats = new AtomicBoolean(false);

    /** Toggle: overlay the regions updated in the latest frame (GUI viewer). */
    private final AtomicBoolean showUpdateRegions = new AtomicBoolean(false);

    /** Tile rectangles updated in the most recently completed frame (set on FRM). */
    private final AtomicReference<List<Rectangle>> lastUpdatedRegions =
            new AtomicReference<>(List.of());

    /** Wall-clock millis when the most recent frame completed (set on FRM). */
    private final AtomicLong lastFrameCompletedMs = new AtomicLong(0);

    /** The composed image painted by the UI. */
    private final AtomicReference<BufferedImage> composedImage = new AtomicReference<>();

    /** Tiles received but not yet decoded. */
    private final ConcurrentLinkedQueue<Message.SubImage> pendingTiles = new ConcurrentLinkedQueue<>();

    /** Tile edge length in pixels (from {@code TILE}). */
    private final AtomicInteger tileSize = new AtomicInteger(0);

    /** Cursor position (native coordinates). */
    private final AtomicInteger cursorX = new AtomicInteger(0);
    private final AtomicInteger cursorY = new AtomicInteger(0);

    /** Last diagnostics report received from the sender (DBG). */
    private final AtomicReference<String> debugText = new AtomicReference<>();

    /** Incremented on each report, so the UI can tell a fresh reply from a stale one. */
    private final AtomicInteger debugVersion = new AtomicInteger(0);

    /**
     * Wall-clock millis of the last bytes received from the host, or 0 when no
     * baseline is established. The {@link HostWatchdog} uses it.
     */
    private final AtomicLong lastPeerBytesMs = new AtomicLong(0);

    /** How long the host may stay silent before the viewer drops the connection. */
    private final AtomicInteger peerTimeoutMs = new AtomicInteger(20000);

    private ViewerMemory() {
    }

    public static ViewerMemory getInstance() {
        return INSTANCE;
    }

    public AtomicInteger getDisplayWidth() {
        return displayWidth;
    }

    public AtomicInteger getDisplayHeight() {
        return displayHeight;
    }

    public AtomicInteger getNativeWidth() {
        return nativeWidth;
    }

    public AtomicInteger getNativeHeight() {
        return nativeHeight;
    }

    public AtomicInteger getFrameVersion() {
        return frameVersion;
    }

    public AtomicInteger getTilesInFrame() {
        return tilesInFrame;
    }

    public AtomicInteger getLastFrameTiles() {
        return lastFrameTiles;
    }

    public AtomicInteger getLastFrameTotalTiles() {
        return lastFrameTotalTiles;
    }

    public AtomicLong getLastFrameBytes() {
        return lastFrameBytes;
    }

    public AtomicReference<Command.Codec> getCodec() {
        return codec;
    }

    public AtomicInteger getWorkerThreads() {
        return workerThreads;
    }

    public AtomicInteger getCompressionQuality() {
        return compressionQuality;
    }

    public AtomicInteger getHarvestIntervalMs() {
        return harvestIntervalMs;
    }

    public AtomicInteger getCompressionIntervalMs() {
        return compressionIntervalMs;
    }

    public AtomicInteger getCursorIntervalMs() {
        return cursorIntervalMs;
    }

    public AtomicInteger getSendIntervalMs() {
        return sendIntervalMs;
    }

    public AtomicBoolean getIncrementalPaint() {
        return incrementalPaint;
    }

    public AtomicBoolean getShowStats() {
        return showStats;
    }

    public AtomicBoolean getShowUpdateRegions() {
        return showUpdateRegions;
    }

    public AtomicReference<List<Rectangle>> getLastUpdatedRegions() {
        return lastUpdatedRegions;
    }

    public AtomicLong getLastFrameCompletedMs() {
        return lastFrameCompletedMs;
    }

    public AtomicReference<BufferedImage> getComposedImage() {
        return composedImage;
    }

    public ConcurrentLinkedQueue<Message.SubImage> getPendingTiles() {
        return pendingTiles;
    }

    public AtomicInteger getTileSize() {
        return tileSize;
    }

    public AtomicInteger getCursorX() {
        return cursorX;
    }

    public AtomicInteger getCursorY() {
        return cursorY;
    }

    public AtomicReference<String> getDebugText() {
        return debugText;
    }

    public AtomicInteger getDebugVersion() {
        return debugVersion;
    }

    public AtomicLong getLastPeerBytesMs() {
        return lastPeerBytesMs;
    }

    public AtomicInteger getPeerTimeoutMs() {
        return peerTimeoutMs;
    }
}
