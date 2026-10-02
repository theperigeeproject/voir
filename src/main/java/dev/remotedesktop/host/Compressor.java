package dev.remotedesktop.host;

import dev.remotedesktop.protocol.Protocol;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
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
 * configurable via {@link HostMemory#getTileSize()}). Each tile is compared
 * against the previous frame's tile; only changed tiles are re-encoded,
 * unchanged tiles keep their previous bytes. The codec (JPEG, PNG, or mixed)
 * is configurable via {@link HostMemory#getCodecType()}.</p>
 *
 * <p>Publication is skipped while the transmitter is mid-send
 * ({@link HostMemory#getTransmitting()}), so a frame is never torn or replaced
 * under the transmitter. Each publication bumps {@link HostMemory#getGeneration()},
 * which the transmitter uses to detect new work.</p>
 */
public final class Compressor extends HostLoopRunner {

    /** Timestamp of the last frame that was compressed. */
    private long lastCompressedTimestamp = 0;

    /** The last scaled frame that was encoded (used for change detection). */
    private BufferedImage lastFrame = null;

    private final ExecutorService pool;
    private TileGrid grid;
    private TileComparator comparator;
    private int lastTileSize = -1;
    private int lastCodecType = -1;

    public Compressor() {
        this(Runtime.getRuntime().availableProcessors());
    }

    public Compressor(int threads) {
        super(150);
        this.pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "tile-compare");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    protected void tick() {
        if (memory.getTransmitting().get()) {
            return;
        }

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

        if (grid == null || !grid.matches(w, h) || lastTileSize != tileSize) {
            grid = new TileGrid(w, h, tileSize);
            comparator = new TileComparator(grid, pool);
            lastTileSize = tileSize;
            lastFrame = null;
        }

        boolean[] changed;
        if (lastFrame != null && lastCodecType == codecType) {
            changed = comparator.compare(scaled, lastFrame);
        } else {
            changed = new boolean[grid.tileCount()];
            Arrays.fill(changed, true);
        }

        FrameData previous = memory.getFrame().get();
        byte[][] buffers = new byte[grid.tileCount()][];
        int[] types = new int[grid.tileCount()];
        for (int i = 0; i < grid.tileCount(); i++) {
            if (changed[i]) {
                EncodedTile encoded = encodeTile(scaled, grid.tile(i), memory.getCompressionQuality().get(), codecType);
                buffers[i] = encoded.bytes;
                types[i] = encoded.type;
            } else {
                buffers[i] = (previous != null && previous.buffers.length == buffers.length)
                        ? previous.buffers[i] : null;
                types[i] = (previous != null && previous.types.length == types.length)
                        ? previous.types[i] : Protocol.TYPE_JPG;
            }
        }

        FrameData data = new FrameData(buffers, types, changed,
                grid.cols(), grid.rows(), w, h, tileSize);

        memory.getFrame().set(data);
        memory.getGeneration().incrementAndGet();
        memory.getOutputWidth().set(w);
        memory.getOutputHeight().set(h);
        memory.getCodecType().set(codecType);

        lastFrame = scaled;
        lastCodecType = codecType;
        lastCompressedTimestamp = harvestTs;
    }

    private EncodedTile encodeTile(BufferedImage source, TileGrid.Tile tile, int quality, int codecType) {
        BufferedImage sub = source.getSubimage(tile.fromX, tile.fromY, tile.width(), tile.height());
        if (codecType == Protocol.TYPE_PNG) {
            return new EncodedTile(encodePng(sub), Protocol.TYPE_PNG);
        }
        if (codecType == Protocol.TYPE_MIXED) {
            byte[] jpg = encodeJpeg(sub, quality);
            byte[] png = encodePng(sub);
            if (png.length < jpg.length) {
                return new EncodedTile(png, Protocol.TYPE_PNG);
            }
            return new EncodedTile(jpg, Protocol.TYPE_JPG);
        }
        return new EncodedTile(encodeJpeg(sub, quality), Protocol.TYPE_JPG);
    }

    /** A tile's encoded bytes plus its concrete wire type. */
    private static final class EncodedTile {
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
        try {
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality / 100f);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(image, null, null), param);
            }
            writer.dispose();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("JPEG encoding failed", e);
        }
    }

    private byte[] encodePng(BufferedImage image) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("PNG encoding failed", e);
        }
    }

}
