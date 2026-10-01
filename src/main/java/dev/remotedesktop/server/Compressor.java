package dev.remotedesktop.server;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Compresses the latest captured frame into a JPEG and stores it in the
 * output buffer.
 *
 * <p>If the newly captured frame is pixel-identical to the previous one, no
 * re-encoding is done: {@link Memory#getSameBuffer()} is set to true and the
 * previous output buffer is kept.</p>
 */
public final class Compressor extends ServerLoopRunner {

    /** Timestamp of the last frame that was compressed. */
    private long lastCompressedTimestamp = 0;

    /** The last frame that was encoded (used for change detection). */
    private BufferedImage lastFrame = null;

    private final BufferedImageComparator comparator = new BufferedImageComparator();

    public Compressor() {
        super(150);
    }

    @Override
    protected void tick() {
        long harvestTs = memory.getHarvestTimestamp().get();
        if (harvestTs == lastCompressedTimestamp) {
            return;
        }

        BufferedImage front = memory.getFront();
        if (front == null) {
            return;
        }

        if (lastFrame != null && comparator.compare(front, lastFrame) == 0) {
            memory.getSameBuffer().set(true);
            lastCompressedTimestamp = harvestTs;
            return;
        }

        BufferedImage toEncode = scaleDown(front, memory.getCompressionScaleDown().get());
        byte[] jpg = encodeJpeg(toEncode, memory.getCompressionQuality().get());
        memory.getOutputBuffer().set(jpg);
        memory.getOutputWidth().set(toEncode.getWidth());
        memory.getOutputHeight().set(toEncode.getHeight());
        memory.getSameBuffer().set(false);
        lastFrame = front;

        lastCompressedTimestamp = harvestTs;
    }

    private BufferedImage scaleDown(BufferedImage source, int scaleDownPercent) {
        if (scaleDownPercent >= 100) {
            return source;
        }
        int w = Math.max(1, source.getWidth() * scaleDownPercent / 100);
        int h = Math.max(1, source.getHeight() * scaleDownPercent / 100);
        BufferedImage scaled = new BufferedImage(w, h, source.getType());
        Graphics2D g = scaled.createGraphics();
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

}
