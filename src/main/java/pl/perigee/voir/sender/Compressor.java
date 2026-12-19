package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Compresses the latest captured frame into per-tile images and publishes them
 * as an immutable {@link FrameData} snapshot.
 *
 * <p>The frame is scaled, then divided into a {@link TileGrid} (tile size
 * configurable via {@link SenderMemory#getTileSize()}). Each tile is compared
 * against the previous frame's tile; only changed tiles are re-encoded,
 * unchanged tiles keep their previous bytes. The codec (JPEG, PNG, or one of the
 * two mixed modes) is configurable via {@link SenderMemory#getCodecType()}.</p>
 *
 * <p>When the encoding settings change (the codec, or the quality in a mode that
 * can produce JPEG), the previous bytes no longer match them. The next tick then
 * re-encodes every tile at the new settings, changed or not, so that the whole
 * screen is sent once (TDD-0004). PNG ignores quality, so a new quality alone
 * re-encodes nothing in PNG mode.</p>
 *
 * <p>The two mixed modes encode a tile twice and differ only in what they
 * optimise:</p>
 * <ul>
 *   <li>{@link Protocol#TYPE_MIXED_SIZE} — send whichever result is smaller.
 *       Optimises bytes on the wire (transfer cost), not fidelity: an only
 *       slightly larger lossless PNG loses to a lossy JPEG.</li>
 *   <li>{@link Protocol#TYPE_MIXED_TIME} — run both encoders in parallel and send
 *       whichever finishes first, abandoning the other. Optimises tile latency.
 *       The loser cannot truly be cancelled (ImageIO offers no hook), so it runs
 *       to completion on a pool thread and its result is discarded.</li>
 * </ul>
 *
 * <p>The worker pool used for tile comparison is sized from
 * {@link SenderMemory#getWorkerThreads()}; when that value changes (e.g. via a
 * {@code SETTHREADS} command from the viewer) the pool is resized on the next
 * tick.</p>
 *
 * <p>Publication is skipped while the transmitter is mid-send
 * ({@link SenderMemory#getTransmitting()}), so a frame is never torn or replaced
 * under the transmitter. Each publication bumps {@link SenderMemory#getGeneration()}
 * and stamps it on the frame and its changed tiles, which the transmitter uses to
 * detect new work.</p>
 */
public final class Compressor extends SenderLoopRunner {

    /**
     * Size of the dedicated race pool for {@link Protocol#TYPE_MIXED_TIME}: one
     * thread per encoder, kept apart from the comparison pool so a race can never
     * starve change detection.
     */
    private static final int RACE_POOL_SIZE = 2;

    /** Timestamp of the last frame that was compressed. */
    private long lastCompressedTimestamp = 0;

    /** The last scaled frame that was encoded (used for change detection). */
    private BufferedImage lastFrame = null;

    private ExecutorService pool;
    private ExecutorService racePool;
    private TileGrid grid;
    private TileComparator comparator;
    private int lastTileSize = -1;
    private int lastCodecType = -1;
    private int lastQuality = -1;
    private int lastThreads = -1;

    /**
     * Cached codec writers, created once per thread and reused for every
     * tile/frame. Creating a writer per tile (via
     * {@code ImageIO.getImageWritersByFormatName}) is a service lookup +
     * instantiation and was a dominant per-tile cost.
     *
     * <p>They are thread-local rather than plain fields because MIXED_TIME can
     * leave a loser still encoding on a pool thread while the next tile's winner
     * starts on another — {@link ImageWriter} is not thread-safe.</p>
     */
    private final ThreadLocal<ImageWriter> jpegWriter =
            ThreadLocal.withInitial(() -> ImageIO.getImageWritersByFormatName("jpg").next());
    private final ThreadLocal<ImageWriter> pngWriter =
            ThreadLocal.withInitial(() -> ImageIO.getImageWritersByFormatName("png").next());

    public Compressor() {
        this(SenderMemory.getInstance().getWorkerThreads().get());
    }

    public Compressor(int threads) {
        super("compressor", 150);
        memory.getWorkerThreads().set(Math.max(1, threads));
        this.pool = newPool(threads);
        this.racePool = newRacePool();
        this.lastThreads = threads;
    }

    @Override
    protected void tick() {
        sleepMs.set(memory.getCompressionIntervalMs().get());
        if (memory.getTransmitting().get()) {
            return;
        }

        resizePoolIfNeeded();

        long harvestTs = memory.getHarvestTimestamp().get();
        if (harvestTs == lastCompressedTimestamp) {
            return;
        }

        BufferedImage front = memory.getFront();
        if (front == null) {
            return;
        }

        BufferedImage scaled = scaleDown(front, memory.getCompressionScaleDown().get());
        int w = scaled.getWidth();
        int h = scaled.getHeight();
        int tileSize = memory.getTileSize().get();
        int codecType = memory.getCodecType().get();
        int quality = memory.getCompressionQuality().get();
        boolean sameEncoding = codecType == lastCodecType
                && (quality == lastQuality || codecType == Protocol.TYPE_PNG);

        if (grid == null || !grid.matches(w, h) || lastTileSize != tileSize) {
            grid = new TileGrid(w, h, tileSize);
            comparator = new TileComparator(grid, pool);
            lastTileSize = tileSize;
            lastFrame = null;
        }

        boolean[] changed;
        if (lastFrame != null && sameEncoding) {
            changed = comparator.compare(scaled, lastFrame);
        } else {
            changed = new boolean[grid.tileCount()];
            Arrays.fill(changed, true);
        }

        FrameData previous = memory.getFrame().get();
        boolean reusable = previous != null && previous.buffers.length == grid.tileCount();
        long generation = memory.getGeneration().get() + 1;
        byte[][] buffers = new byte[grid.tileCount()][];
        int[] types = new int[grid.tileCount()];
        long[] tileGenerations = new long[grid.tileCount()];
        for (int i = 0; i < grid.tileCount(); i++) {
            if (changed[i] || !reusable) {
                EncodedTile encoded = encodeTile(scaled, grid.tile(i), quality, codecType);
                buffers[i] = encoded.bytes;
                types[i] = encoded.type;
                tileGenerations[i] = generation;
            } else {
                buffers[i] = previous.buffers[i];
                types[i] = previous.types[i];
                tileGenerations[i] = previous.tileGenerations[i];
            }
        }

        FrameData data = new FrameData(buffers, types, generation, tileGenerations,
                grid.cols(), grid.rows(), w, h, tileSize);

        memory.getFrame().set(data);
        memory.getGeneration().set(generation);
        memory.getOutputWidth().set(w);
        memory.getOutputHeight().set(h);
        memory.getCodecType().set(codecType);

        lastFrame = scaled;
        lastCodecType = codecType;
        lastQuality = quality;
        lastCompressedTimestamp = harvestTs;
    }

    /** Recreates the worker pool when the configured thread count changes. */
    private void resizePoolIfNeeded() {
        int threads = Math.max(1, memory.getWorkerThreads().get());
        if (threads == lastThreads) {
            return;
        }
        ExecutorService old = pool;
        pool = newPool(threads);
        lastThreads = threads;
        if (grid != null) {
            comparator = new TileComparator(grid, pool);
        }
        if (old != null) {
            old.shutdownNow();
        }
    }

    private static ExecutorService newPool(int threads) {
        return Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "tile-compare");
            t.setDaemon(true);
            return t;
        });
    }

    private static ExecutorService newRacePool() {
        return Executors.newFixedThreadPool(RACE_POOL_SIZE, r -> {
            Thread t = new Thread(r, "tile-race");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Encodes one tile in the requested mode.
     *
     * <p>Package-private so tests can pin the mixed-mode contracts without going
     * through a full capture/compare cycle.</p>
     */
    EncodedTile encodeTile(BufferedImage source, TileGrid.Tile tile, int quality, int codecType) {
        BufferedImage sub = source.getSubimage(tile.fromX, tile.fromY, tile.width(), tile.height());
        if (codecType == Protocol.TYPE_PNG) {
            return new EncodedTile(encodePng(sub), Protocol.TYPE_PNG);
        }
        if (codecType == Protocol.TYPE_MIXED_SIZE) {
            return encodeMixedSize(sub, quality);
        }
        if (codecType == Protocol.TYPE_MIXED_TIME) {
            return encodeMixedTime(sub, quality);
        }
        return new EncodedTile(encodeJpeg(sub, quality), Protocol.TYPE_JPG);
    }

    /** Both encoders, smaller result wins. Bytes over the wire, not fidelity. */
    private EncodedTile encodeMixedSize(BufferedImage sub, int quality) {
        byte[] jpg = encodeJpeg(sub, quality);
        byte[] png = encodePng(sub);
        if (png.length < jpg.length) {
            return new EncodedTile(png, Protocol.TYPE_PNG);
        }
        return new EncodedTile(jpg, Protocol.TYPE_JPG);
    }

    /**
     * Both encoders in parallel, first result wins and the other is abandoned.
     *
     * <p>{@code invokeAny} returns as soon as one task completes and cancels the
     * rest. ImageIO ignores interrupts, so the loser usually runs to completion
     * on its pool thread — that is the price of optimising for latency. If either
     * encoder fails, fall back to JPEG rather than dropping the tile.</p>
     */
    private EncodedTile encodeMixedTime(BufferedImage sub, int quality) {
        Callable<EncodedTile> jpeg = () -> new EncodedTile(encodeJpeg(sub, quality), Protocol.TYPE_JPG);
        Callable<EncodedTile> png = () -> new EncodedTile(encodePng(sub), Protocol.TYPE_PNG);
        try {
            return racePool.invokeAny(List.of(jpeg, png));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new EncodedTile(encodeJpeg(sub, quality), Protocol.TYPE_JPG);
        } catch (ExecutionException e) {
            return new EncodedTile(encodeJpeg(sub, quality), Protocol.TYPE_JPG);
        }
    }

    /** A tile's encoded bytes plus its concrete wire type. */
    static final class EncodedTile {
        final byte[] bytes;
        final int type;

        EncodedTile(byte[] bytes, int type) {
            this.bytes = bytes;
            this.type = type;
        }
    }

    private BufferedImage scaleDown(BufferedImage source, int scaleDownPercent) {
        if (scaleDownPercent >= 100) {
            return source;
        }
        int w = Math.max(1, source.getWidth() * scaleDownPercent / 100);
        int h = Math.max(1, source.getHeight() * scaleDownPercent / 100);
        BufferedImage scaled = new BufferedImage(w, h, source.getType());
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        return scaled;
    }

    private byte[] encodeJpeg(BufferedImage image, int quality) {
        ImageWriter writer = jpegWriter.get();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality / 100f);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(image, null, null), param);
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("JPEG encoding failed", e);
        } finally {
            writer.reset();
        }
    }

    private byte[] encodePng(BufferedImage image) {
        ImageWriter writer = pngWriter.get();
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(image, null, null), null);
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("PNG encoding failed", e);
        } finally {
            writer.reset();
        }
    }

}
