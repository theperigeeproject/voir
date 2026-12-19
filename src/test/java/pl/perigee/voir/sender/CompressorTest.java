package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pins how the compressor turns a captured screen into a published frame. */
class CompressorTest {

    private static final int TILE = 64;

    private final SenderMemory memory = SenderMemory.getInstance();
    private final int originalTileSize = memory.getTileSize().get();
    private final int originalCodec = memory.getCodecType().get();
    private final int originalThreads = memory.getWorkerThreads().get();

    @BeforeEach
    void setUp() {
        memory.getTransmitting().set(false);
        memory.getFrame().set(null);
        memory.getTileSize().set(TILE);
    }

    @AfterEach
    void tearDown() {
        // The test screen changes the codec when read, so it must not stay around.
        memory.setBack(null);
        memory.swap();
        memory.getFrame().set(null);
        memory.getOutputWidth().set(0);
        memory.getOutputHeight().set(0);
        memory.getTileSize().set(originalTileSize);
        memory.getCodecType().set(originalCodec);
        memory.getWorkerThreads().set(originalThreads);
    }

    @Test
    void codecChangeDuringCompressionIsKept() {
        memory.getCodecType().set(Protocol.TYPE_JPG);
        // SETCODEC arrives from the connection thread while this frame is encoded.
        BufferedImage screen = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_RGB) {
            @Override
            public BufferedImage getSubimage(int x, int y, int w, int h) {
                memory.getCodecType().set(Protocol.TYPE_PNG);
                return super.getSubimage(x, y, w, h);
            }
        };
        memory.setBack(screen);
        memory.swap();
        memory.getHarvestTimestamp().incrementAndGet();

        new Compressor(1).tick();

        assertEquals(Protocol.TYPE_JPG, memory.getFrame().get().types[0], "frame in progress");
        assertEquals(Protocol.TYPE_PNG, memory.getCodecType().get(), "requested codec");
    }
}
