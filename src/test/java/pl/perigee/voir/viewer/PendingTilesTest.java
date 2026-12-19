package pl.perigee.voir.viewer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pl.perigee.voir.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;

class PendingTilesTest {

    private final PendingTiles pending = new PendingTiles();

    @Test
    void aNewVersionOfATileReplacesTheWaitingOne() {
        // E.g. a fast connection while the decoder is busy or not drawing yet.
        for (int i = 0; i < 10_000; i++) {
            pending.add(new Message.SubImage(0, 0, 64, 64, 0, new byte[]{0}));
        }
        Message.SubImage newest = new Message.SubImage(0, 0, 64, 64, 0, new byte[]{1});
        pending.add(newest);

        assertEquals(1, pending.size());
        assertSame(newest, pending.drain().get(0));
    }

    @Test
    void keepsTheOrderOfArrival() {
        Message.SubImage large = new Message.SubImage(0, 0, 512, 512, 0, new byte[]{1});
        Message.SubImage oldTile = new Message.SubImage(0, 0, 256, 256, 0, new byte[]{2});
        Message.SubImage other = new Message.SubImage(256, 0, 256, 256, 0, new byte[]{3});
        Message.SubImage newTile = new Message.SubImage(0, 0, 256, 256, 0, new byte[]{4});
        for (Message.SubImage tile : List.of(oldTile, large, other, newTile)) {
            pending.add(tile);
        }

        // The overlapping large tile arrived before newTile and must stay before it.
        assertEquals(List.of(large, other, newTile), pending.drain());
        assertTrue(pending.isEmpty());
    }
}
