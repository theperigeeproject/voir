package dev.remotedesktop.server;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Singleton holding the screenshot buffers, tile output buffers, and harvesting controls.
 *
 * <p>Double-buffered ping-pong: two holders alternate roles. The harvester
 * writes to the back buffer, then swaps; consumers always read the front
 * buffer and never observe a half-written frame.</p>
 */
public final class Memory {

    private static final Memory INSTANCE = new Memory();

    private final AtomicReference<BufferedImage> bufferA = new AtomicReference<>();
    private final AtomicReference<BufferedImage> bufferB = new AtomicReference<>();

    /** 0 = bufferA is front, 1 = bufferB is front. */
    private final AtomicInteger frontIndex = new AtomicInteger(0);

    /** Per-tile JPEG bytes (row-major), ready to be sent to clients. */
    private final AtomicReference<byte[][]> tileBuffers = new AtomicReference<>();

    /** Per-tile changed flag: true = changed, false = unchanged. */
    private final AtomicReference<boolean[]> tileChanged = new AtomicReference<>();

    /** Per-tile concrete wire type ({@code TYPE_JPG} or {@code TYPE_PNG}). */
    private final AtomicReference<int[]> tileTypes = new AtomicReference<>();

    /** Tile grid dimensions. */
    private final AtomicInteger tileCols = new AtomicInteger(0);
    private final AtomicInteger tileRows = new AtomicInteger(0);

    /** Timestamp (millis) of the last captured frame. */
    private final AtomicLong harvestTimestamp = new AtomicLong(0);

    /** JPEG compression quality (1-100). */
    private final AtomicInteger compressionQuality = new AtomicInteger(70);

    /** Tile edge length in pixels. */
    private final AtomicInteger tileSize = new AtomicInteger(256);

    /** Output codec mode: {@code TYPE_JPG}, {@code TYPE_PNG}, or {@code TYPE_MIXED}. */
    private final AtomicInteger codecType = new AtomicInteger(0);

    /** Scale-down factor as % of original size (1-100). */
    private final AtomicInteger compressionScaleDown = new AtomicInteger(100);

    /** When true, harvesting/compression is skipped. Off by default. */
    private final AtomicBoolean skipHarvesting = new AtomicBoolean(false);

    /** When true, the server shuts down. Off by default. */
    private final AtomicBoolean killswitch = new AtomicBoolean(false);

    /** Screen dimensions. */
    private final AtomicInteger screenX = new AtomicInteger(0);
    private final AtomicInteger screenY = new AtomicInteger(0);

    /** Dimensions of the scaled-down output image. */
    private final AtomicInteger outputWidth = new AtomicInteger(0);
    private final AtomicInteger outputHeight = new AtomicInteger(0);

    /** Mouse position. */
    private final AtomicInteger mouseX = new AtomicInteger(0);
    private final AtomicInteger mouseY = new AtomicInteger(0);

    private Memory() {
    }

    public static Memory getInstance() {
        return INSTANCE;
    }

    /** Returns the currently readable (front) frame, or null if none yet. */
    public BufferedImage getFront() {
        return frontIndex.get() == 0 ? bufferA.get() : bufferB.get();
    }

    /** Writes a freshly captured frame into the back buffer. */
    public void setBack(BufferedImage frame) {
        if (frontIndex.get() == 0) {
            bufferB.set(frame);
        } else {
            bufferA.set(frame);
        }
    }

    /** Promotes the back buffer to front (ping-pong swap). */
    public void swap() {
        frontIndex.set(frontIndex.get() == 0 ? 1 : 0);
    }

    public AtomicReference<byte[][]> getTileBuffers() {
        return tileBuffers;
    }

    public AtomicReference<boolean[]> getTileChanged() {
        return tileChanged;
    }

    public AtomicReference<int[]> getTileTypes() {
        return tileTypes;
    }

    public AtomicInteger getTileCols() {
        return tileCols;
    }

    public AtomicInteger getTileRows() {
        return tileRows;
    }

    public AtomicLong getHarvestTimestamp() {
        return harvestTimestamp;
    }

    public AtomicInteger getCompressionQuality() {
        return compressionQuality;
    }

    public AtomicInteger getCompressionScaleDown() {
        return compressionScaleDown;
    }

    public AtomicInteger getTileSize() {
        return tileSize;
    }

    public AtomicInteger getCodecType() {
        return codecType;
    }

    public AtomicBoolean getSkipHarvesting() {
        return skipHarvesting;
    }

    public AtomicBoolean getKillswitch() {
        return killswitch;
    }

    public AtomicInteger getScreenX() {
        return screenX;
    }

    public AtomicInteger getScreenY() {
        return screenY;
    }

    public AtomicInteger getMouseX() {
        return mouseX;
    }

    public AtomicInteger getMouseY() {
        return mouseY;
    }

    public AtomicInteger getOutputWidth() {
        return outputWidth;
    }

    public AtomicInteger getOutputHeight() {
        return outputHeight;
    }
}
