package dev.remotedesktop.server;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Singleton holding the screenshot buffers, output buffer, and harvesting controls.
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

    /** Output buffer: JPEG bytes ready to be sent to clients. */
    private final AtomicReference<byte[]> outputBuffer = new AtomicReference<>();

    /** Timestamp (millis) of the last captured frame. */
    private final AtomicLong harvestTimestamp = new AtomicLong(0);

    /** JPEG compression quality (1-100). */
    private final AtomicInteger compressionQuality = new AtomicInteger(70);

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

    /** Whether the latest captured frame is identical to the previous one. */
    private final AtomicBoolean sameBuffer = new AtomicBoolean(false);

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

    public AtomicReference<byte[]> getOutputBuffer() {
        return outputBuffer;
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

    public AtomicBoolean getSameBuffer() {
        return sameBuffer;
    }
}
