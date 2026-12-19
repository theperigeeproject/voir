package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.protocol.Message;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * Decodes incoming tiles and composites them into the viewer's canvas.
 *
 * <p>The working canvas is persistent: unchanged tiles (not sent by the
 * host) keep their previous pixels. In incremental mode each decoded tile
 * is immediately blitted into the composed image; otherwise the composed image
 * is only published when a full frame boundary ({@code FRM}) arrives.</p>
 */
public final class ImageDecoder extends LoopRunner {

    /** Short enough to show 60 fps; a tick without new tiles does next to nothing. */
    private static final int DECODE_INTERVAL_MS = 5;

    private final ViewerMemory memory = ViewerMemory.getInstance();

    /** Persistent working canvas (accumulates tiles across frames). */
    private BufferedImage working = null;

    /** The frame version last published to the composed image. */
    private int lastFrameVersion = 0;

    /** Whether the working canvas has tiles the composed image does not. */
    private boolean unpublished = false;

    public ImageDecoder() {
        super(DECODE_INTERVAL_MS);
    }

    @Override
    protected void tick() {
        int w = memory.getDisplayWidth().get();
        int h = memory.getDisplayHeight().get();
        if (w <= 0 || h <= 0) {
            return;
        }

        boolean incremental = memory.getIncrementalPaint().get();

        if (working == null || working.getWidth() != w || working.getHeight() != h) {
            working = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        }

        BufferedImage composed = null;
        if (incremental) {
            composed = memory.getComposedImage().get();
            if (composed == null || composed.getWidth() != w || composed.getHeight() != h) {
                composed = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                memory.getComposedImage().set(composed);
            }
        }

        // Read before taking the tiles: every tile of this frame is queued before
        // its FRM bumps the version, so all of them are among the tiles taken.
        // Read after, it could cover tiles that arrived during the decode, and
        // the published frame would lack them until the next one.
        int version = memory.getFrameVersion().get();

        for (Message.SubImage tile : memory.getPendingTiles().drain()) {
            BufferedImage decoded = decode(tile.data());
            if (decoded == null) {
                continue;
            }
            blit(working, decoded, tile.x(), tile.y());
            unpublished = true;
            if (incremental && composed != null) {
                blit(composed, decoded, tile.x(), tile.y());
            }
        }

        if (!incremental && version != lastFrameVersion) {
            // The host also marks frames in which nothing changed.
            if (unpublished) {
                memory.getComposedImage().set(copy(working));
                unpublished = false;
            }
            lastFrameVersion = version;
        }
    }

    private static BufferedImage decode(byte[] raw) {
        try {
            return ImageIO.read(new ByteArrayInputStream(raw));
        } catch (IOException e) {
            return null;
        }
    }

    private static void blit(BufferedImage target, BufferedImage tile, int x, int y) {
        Graphics2D g = target.createGraphics();
        g.drawImage(tile, x, y, null);
        g.dispose();
    }

    private static BufferedImage copy(BufferedImage source) {
        BufferedImage copy = new BufferedImage(
                source.getWidth(), source.getHeight(), source.getType());
        Graphics2D g = copy.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return copy;
    }
}
