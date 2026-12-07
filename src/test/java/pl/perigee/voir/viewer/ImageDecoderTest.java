package pl.perigee.voir.viewer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pl.perigee.voir.protocol.Message;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ImageDecoderTest {

    private final ViewerMemory memory = ViewerMemory.getInstance();
    private final ImageDecoder decoder = new ImageDecoder();

    @BeforeEach
    void reset() {
        memory.getDisplayWidth().set(0);
        memory.getDisplayHeight().set(0);
        memory.getNativeWidth().set(0);
        memory.getNativeHeight().set(0);
        memory.getFrameVersion().set(0);
        memory.getPendingTiles().clear();
        memory.getComposedImage().set(null);
        memory.getIncrementalPaint().set(false);
    }

    @Test
    void noDisplaySizeDoesNothing() {
        decoder.tick();
        assertNull(memory.getComposedImage().get());
    }

    @Test
    void fullFramePublishesComposedImage() {
        memory.getDisplayWidth().set(512);
        memory.getDisplayHeight().set(256);
        memory.getPendingTiles().add(new Message.SubImage(0, 0, 256, 256, 0, jpeg(256, 256, Color.WHITE)));
        memory.getPendingTiles().add(new Message.SubImage(256, 0, 256, 256, 0, jpeg(256, 256, Color.BLACK)));
        memory.getFrameVersion().incrementAndGet();

        decoder.tick();

        BufferedImage img = memory.getComposedImage().get();
        assertNotNull(img);
        assertEquals(512, img.getWidth());
        assertEquals(256, img.getHeight());
        assertTrue(isLight(img.getRGB(128, 128)), "left tile should be white");
        assertTrue(isDark(img.getRGB(384, 128)), "right tile should be black");
    }

    @Test
    void incrementalPaintsAsTilesArrive() {
        memory.getIncrementalPaint().set(true);
        memory.getDisplayWidth().set(512);
        memory.getDisplayHeight().set(256);
        memory.getPendingTiles().add(new Message.SubImage(0, 0, 256, 256, 0, jpeg(256, 256, Color.WHITE)));

        decoder.tick();

        BufferedImage img = memory.getComposedImage().get();
        assertNotNull(img);
        assertTrue(isLight(img.getRGB(128, 128)));
    }

    @Test
    void backlogIsReducedToTheNewestVersionOfEachTile() {
        Message.SubImage large = new Message.SubImage(0, 0, 512, 512, 0, new byte[]{1});
        Message.SubImage oldTile = new Message.SubImage(0, 0, 256, 256, 0, new byte[]{2});
        Message.SubImage other = new Message.SubImage(256, 0, 256, 256, 0, new byte[]{3});
        Message.SubImage newTile = new Message.SubImage(0, 0, 256, 256, 0, new byte[]{4});
        memory.getPendingTiles().addAll(List.of(oldTile, large, other, newTile));

        // The overlapping large tile arrived before newTile and must stay before it.
        assertEquals(List.of(large, other, newTile), List.copyOf(decoder.takePendingTiles()));
        assertTrue(memory.getPendingTiles().isEmpty());
    }

    @Test
    void unchangedTilesRetainPreviousPixels() {
        memory.getDisplayWidth().set(512);
        memory.getDisplayHeight().set(256);

        // Frame 1: only the left tile changes.
        memory.getPendingTiles().add(new Message.SubImage(0, 0, 256, 256, 0, jpeg(256, 256, Color.WHITE)));
        memory.getFrameVersion().incrementAndGet();
        decoder.tick();

        // Frame 2: only the right tile changes (left is unchanged, not resent).
        memory.getPendingTiles().add(new Message.SubImage(256, 0, 256, 256, 0, jpeg(256, 256, Color.BLACK)));
        memory.getFrameVersion().incrementAndGet();
        decoder.tick();

        BufferedImage img = memory.getComposedImage().get();
        assertTrue(isLight(img.getRGB(128, 128)), "left tile should retain white");
        assertTrue(isDark(img.getRGB(384, 128)), "right tile should be black");
    }

    @Test
    void aFrameWithoutTilesKeepsTheComposedImage() {
        memory.getDisplayWidth().set(256);
        memory.getDisplayHeight().set(256);
        memory.getPendingTiles().add(new Message.SubImage(0, 0, 256, 256, 0, jpeg(256, 256, Color.WHITE)));
        memory.getFrameVersion().incrementAndGet();
        decoder.tick();
        BufferedImage published = memory.getComposedImage().get();

        memory.getFrameVersion().incrementAndGet();
        decoder.tick();

        assertSame(published, memory.getComposedImage().get());
    }

    private static byte[] jpeg(int w, int h, Color color) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ImageIO.write(img, "jpg", baos);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return baos.toByteArray();
    }

    private static boolean isLight(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return r > 0xF0 && g > 0xF0 && b > 0xF0;
    }

    private static boolean isDark(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return r < 0x0F && g < 0x0F && b < 0x0F;
    }
}
