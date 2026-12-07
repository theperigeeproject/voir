package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.image.BufferedImage;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A new JPEG quality must reach the whole screen, not only the parts that move. */
class CompressorQualityTest {

    private static final int TILE = 64;

    private final SenderMemory memory = SenderMemory.getInstance();
    private final int originalTileSize = memory.getTileSize().get();
    private final int originalCodec = memory.getCodecType().get();
    private final int originalQuality = memory.getCompressionQuality().get();
    private final int originalThreads = memory.getWorkerThreads().get();
    private final BufferedImage screen = noise();

    @BeforeEach
    void setUp() {
        memory.getTransmitting().set(false);
        memory.getFrame().set(null);
        memory.getTileSize().set(TILE);
        memory.getCompressionQuality().set(10);
    }

    @AfterEach
    void tearDown() {
        memory.getFrame().set(null);
        memory.getTileSize().set(originalTileSize);
        memory.getCodecType().set(originalCodec);
        memory.getCompressionQuality().set(originalQuality);
        memory.getWorkerThreads().set(originalThreads);
        memory.getOutputWidth().set(0);
        memory.getOutputHeight().set(0);
    }

    @Test
    void newQualityReencodesAStillScreen() {
        memory.getCodecType().set(Protocol.TYPE_JPG);
        Compressor compressor = new Compressor(1);
        FrameData low = compress(compressor);

        memory.getCompressionQuality().set(95);
        FrameData high = compress(compressor);

        assertTrue(high.buffers[0].length > low.buffers[0].length, "encoded at the new quality");
        assertEquals(high.generation, high.tileGenerations[0], "due to be sent");

        FrameData unchanged = compress(compressor);
        assertEquals(high.generation, unchanged.tileGenerations[0], "sent only once");
    }

    @Test
    void qualityDoesNotMatterForPng() {
        memory.getCodecType().set(Protocol.TYPE_PNG);
        Compressor compressor = new Compressor(1);
        FrameData before = compress(compressor);

        memory.getCompressionQuality().set(95);
        FrameData after = compress(compressor);

        assertEquals(before.generation, after.tileGenerations[0], "lossless tiles are not resent");
    }

    private FrameData compress(Compressor compressor) {
        memory.setBack(screen);
        memory.swap();
        memory.getHarvestTimestamp().incrementAndGet();
        compressor.tick();
        return memory.getFrame().get();
    }

    private static BufferedImage noise() {
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        return image;
    }
}
