package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.protocol.SuperKeyType;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

/**
 * Singleton holding the sender's screenshot buffers, frame output, and
 * harvesting controls.
 *
 * <p>Double-buffered ping-pong: two holders alternate roles. The harvester
 * writes to the back buffer, then swaps; consumers always read the front
 * buffer and never observe a half-written frame.</p>
 */
public final class SenderMemory {

    private static final SenderMemory INSTANCE = new SenderMemory();

    private final AtomicReference<BufferedImage> bufferA = new AtomicReference<>();
    private final AtomicReference<BufferedImage> bufferB = new AtomicReference<>();

    /** 0 = bufferA is front, 1 = bufferB is front. */
    private final AtomicInteger frontIndex = new AtomicInteger(0);

    /** The latest published frame (buffers + types + changed flags, atomic). */
    private final AtomicReference<FrameData> frame = new AtomicReference<>();

    /** Monotonic counter incremented on each frame publication. */
    private final AtomicLong generation = new AtomicLong(0);

    /** True while the transmitter is mid-send; the compressor skips publishing. */
    private final AtomicBoolean transmitting = new AtomicBoolean(false);

    /** Timestamp (millis) of the last captured frame. */
    private final AtomicLong harvestTimestamp = new AtomicLong(0);

    /** JPEG compression quality (1-100). */
    private final AtomicInteger compressionQuality = new AtomicInteger(70);

    /** Tile edge length in pixels. */
    private final AtomicInteger tileSize = new AtomicInteger(256);

    /** Number of worker threads used for tile compare/compress. */
    private final AtomicInteger workerThreads =
            new AtomicInteger(Runtime.getRuntime().availableProcessors());

    /** Output codec mode: {@code TYPE_JPG}, {@code TYPE_PNG}, or {@code TYPE_MIXED}. */
    private final AtomicInteger codecType = new AtomicInteger(0);

    /** Scale-down factor as % of original size (1-100). */
    private final AtomicInteger compressionScaleDown = new AtomicInteger(100);

    /** Harvest (screen capture) loop interval in milliseconds. */
    private final AtomicInteger harvestIntervalMs = new AtomicInteger(Protocol.DEFAULT_HARVEST_INTERVAL_MS);

    /** Compression loop interval in milliseconds. */
    private final AtomicInteger compressionIntervalMs = new AtomicInteger(Protocol.DEFAULT_COMPRESSION_INTERVAL_MS);

    /** Cursor tracking loop interval in milliseconds. */
    private final AtomicInteger cursorIntervalMs = new AtomicInteger(Protocol.DEFAULT_CURSOR_INTERVAL_MS);

    /** Sender-connection (read + frame send) loop interval in milliseconds. */
    private final AtomicInteger sendIntervalMs = new AtomicInteger(Protocol.DEFAULT_SEND_INTERVAL_MS);

    /** Super-key mapping applied when executing keyboard input. */
    private final AtomicReference<SuperKeyType> superKeyType = new AtomicReference<>(SuperKeyType.AUTO);

    /** When true, harvesting/compression is skipped. Off by default. */
    private final AtomicBoolean skipHarvesting = new AtomicBoolean(false);

    /** Whether a viewer is currently connected (drives harvest skipping). */
    private final AtomicBoolean clientConnected = new AtomicBoolean(false);

    /** Whether automatic streaming is enabled (AUTO received, STOP not yet). */
    private final AtomicBoolean autoSend = new AtomicBoolean(false);

    /** The current connection's transmitter (set on connect, null on disconnect). */
    private final AtomicReference<Transmitter> transmitter = new AtomicReference<>();

    /** When true, the sender shuts down. Off by default. */
    private final AtomicBoolean killswitch = new AtomicBoolean(false);

    /**
     * Wall-clock millis of the last bytes received from the peer, or 0 when no
     * baseline is established. The {@link PeerWatchdog} uses it to tell a live
     * peer from a half-dead one.
     */
    private final AtomicLong lastPeerBytesMs = new AtomicLong(0);

    /**
     * How long the peer may stay silent before the watchdog closes the
     * transport. The viewer NOOPs every 5 s, so the default is generous.
     */
    private final AtomicInteger peerTimeoutMs = new AtomicInteger(20000);

    /** Screen dimensions. */
    private final AtomicInteger screenX = new AtomicInteger(0);
    private final AtomicInteger screenY = new AtomicInteger(0);

    /** Dimensions of the scaled-down output image. */
    private final AtomicInteger outputWidth = new AtomicInteger(0);
    private final AtomicInteger outputHeight = new AtomicInteger(0);

    /** Mouse position. */
    private final AtomicInteger mouseX = new AtomicInteger(0);
    private final AtomicInteger mouseY = new AtomicInteger(0);

    private SenderMemory() {
    }

    public static SenderMemory getInstance() {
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

    public AtomicReference<FrameData> getFrame() {
        return frame;
    }

    public AtomicLong getGeneration() {
        return generation;
    }

    public AtomicBoolean getTransmitting() {
        return transmitting;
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

    public AtomicReference<SuperKeyType> getSuperKeyType() {
        return superKeyType;
    }

    public AtomicInteger getTileSize() {
        return tileSize;
    }

    public AtomicInteger getWorkerThreads() {
        return workerThreads;
    }

    public AtomicInteger getCodecType() {
        return codecType;
    }

    public AtomicBoolean getSkipHarvesting() {
        return skipHarvesting;
    }

    public AtomicBoolean getClientConnected() {
        return clientConnected;
    }

    public AtomicBoolean getAutoSend() {
        return autoSend;
    }

    public AtomicReference<Transmitter> getTransmitter() {
        return transmitter;
    }

    /** Acquires the transmit lock, blocking briefly until the socket is free. */
    public void acquireTransmitting() {
        while (!transmitting.compareAndSet(false, true)) {
            LockSupport.parkNanos(100_000);
        }
    }

    /** Releases the transmit lock. */
    public void releaseTransmitting() {
        transmitting.set(false);
    }

    public AtomicBoolean getKillswitch() {
        return killswitch;
    }

    public AtomicLong getLastPeerBytesMs() {
        return lastPeerBytesMs;
    }

    public AtomicInteger getPeerTimeoutMs() {
        return peerTimeoutMs;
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
