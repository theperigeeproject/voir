package dev.remotedesktop.client;

import dev.remotedesktop.LoopRunner;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * Decodes the latest raw JPEG into a {@link BufferedImage} and composes a
 * copy with the cursor drawn on top (cursor drawing is a no-op for now).
 */
public final class ImageDecoder extends LoopRunner {

    private final ClientMemory memory = ClientMemory.getInstance();

    /** Reference to the last raw bytes that were decoded. */
    private byte[] lastDecoded = null;

    public ImageDecoder() {
        super(50);
    }

    @Override
    protected void tick() {
        byte[] raw = memory.getRawImage().get();
        if (raw == null || raw == lastDecoded) {
            return;
        }

        BufferedImage decoded = decode(raw);
        if (decoded == null) {
            return;
        }
        memory.getDecodedImage().set(decoded);

        BufferedImage composed = compose(decoded);
        memory.getComposedImage().set(composed);

        lastDecoded = raw;
    }

    private BufferedImage decode(byte[] raw) {
        try {
            return ImageIO.read(new ByteArrayInputStream(raw));
        } catch (IOException e) {
            handleException(e);
            return null;
        }
    }

    private BufferedImage compose(BufferedImage source) {
        BufferedImage copy = new BufferedImage(
                source.getWidth(), source.getHeight(), source.getType());
        Graphics2D g = copy.createGraphics();
        g.drawImage(source, 0, 0, null);
        // Cursor drawing goes here (no-op for now).
        g.dispose();
        return copy;
    }
}
