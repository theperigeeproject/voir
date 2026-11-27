package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.image.BufferedImage;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the contracts of the four tile-encoding modes, and in particular the two
 * mixed ones: MIXED_SIZE optimises bytes on the wire, MIXED_TIME optimises time
 * to first result.
 *
 * <p>Both mixed modes encode the tile twice, so each is verified against the
 * single-mode encodings of the same tile.</p>
 */
class TileCodecModesTest {

    private Compressor compressor;
    private TileGrid grid;

    @BeforeEach
    void setUp() {
        compressor = new Compressor(1);
        grid = new TileGrid(64, 64, 64);
    }

    @Test
    void singleModesReportTheirOwnWireType() {
        BufferedImage image = noisyImage();

        assertEquals(Protocol.TYPE_JPG,
                compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_JPG).type);
        assertEquals(Protocol.TYPE_PNG,
                compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_PNG).type);
    }

    @Test
    void mixedSizePicksTheSmallerResultOnANoisyTile() {
        BufferedImage image = noisyImage();

        Compressor.EncodedTile jpg = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_JPG);
        Compressor.EncodedTile png = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_PNG);
        Compressor.EncodedTile mixed = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_MIXED_SIZE);

        // Noise: JPEG should win, otherwise this test is not testing the choice.
        assertTrue(jpg.bytes.length < png.bytes.length,
                "noise must be cheaper as JPEG (jpg=" + jpg.bytes.length + ", png=" + png.bytes.length + ")");
        assertEquals(Protocol.TYPE_JPG, mixed.type);
        assertArrayEquals(jpg.bytes, mixed.bytes);
    }

    @Test
    void mixedSizePicksTheSmallerResultOnAFlatTile() {
        BufferedImage image = flatImage();

        Compressor.EncodedTile jpg = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_JPG);
        Compressor.EncodedTile png = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_PNG);
        Compressor.EncodedTile mixed = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_MIXED_SIZE);

        // Flat colour: PNG should win, which is the case where MIXED_SIZE gives up
        // fidelity (it picks whatever is smaller, not whatever is lossless).
        assertTrue(png.bytes.length < jpg.bytes.length,
                "flat colour must be cheaper as PNG (png=" + png.bytes.length + ", jpg=" + jpg.bytes.length + ")");
        assertEquals(Protocol.TYPE_PNG, mixed.type);
        assertArrayEquals(png.bytes, mixed.bytes);
    }

    @Test
    void mixedTimeReturnsOneOfTheTwoEncodingsUnchanged() {
        BufferedImage image = noisyImage();

        Compressor.EncodedTile jpg = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_JPG);
        Compressor.EncodedTile png = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_PNG);
        Compressor.EncodedTile mixed = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_MIXED_TIME);

        // Whoever won the race, the bytes must be a complete, valid encoding.
        assertTrue(mixed.bytes.length > 0);
        if (mixed.type == Protocol.TYPE_JPG) {
            assertArrayEquals(jpg.bytes, mixed.bytes);
        } else {
            assertEquals(Protocol.TYPE_PNG, mixed.type);
            assertArrayEquals(png.bytes, mixed.bytes);
        }
    }

    @Test
    void mixedTimeStaysConsistentAcrossRepeatedTiles() {
        BufferedImage image = noisyImage();

        // Losers keep running on the race pool; repeated races must not corrupt
        // the winners (this is why the codec writers are thread-local).
        for (int i = 0; i < 12; i++) {
            Compressor.EncodedTile mixed = compressor.encodeTile(image, grid.tile(0), 70, Protocol.TYPE_MIXED_TIME);
            assertTrue(mixed.bytes.length > 0, "race " + i + " produced no bytes");
            assertTrue(mixed.type == Protocol.TYPE_JPG || mixed.type == Protocol.TYPE_PNG);
        }
    }

    /** Low-entropy image: solid blocks, cheap for PNG, DCT overhead for JPEG. */
    private static BufferedImage flatImage() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int rgb = (x < 32) ? 0xFFFFFF : 0xF0F0F0;
                image.setRGB(x, y, rgb);
            }
        }
        return image;
    }

    /** High-entropy image: per-pixel noise, cheap for JPEG, worst case for PNG. */
    private static BufferedImage noisyImage() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(42);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        return image;
    }
}
