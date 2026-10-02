package dev.remotedesktop.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TileSizeTest {

    @Test
    void enumeratesAllSupportedSizes() {
        int[] sizes = new int[TileSize.values().length];
        for (int i = 0; i < sizes.length; i++) {
            sizes[i] = TileSize.values()[i].size();
        }
        assertEquals(16, sizes[0]);
        assertEquals(32, sizes[1]);
        assertEquals(64, sizes[2]);
        assertEquals(128, sizes[3]);
        assertEquals(256, sizes[4]);
        assertEquals(512, sizes[5]);
    }

    @Test
    void defaultIs256() {
        assertEquals(256, TileSize.DEFAULT.size());
    }

    @Test
    void fromSizeResolvesKnownSizes() {
        assertEquals(TileSize.T16, TileSize.fromSize(16));
        assertEquals(TileSize.T32, TileSize.fromSize(32));
        assertEquals(TileSize.T64, TileSize.fromSize(64));
        assertEquals(TileSize.T128, TileSize.fromSize(128));
        assertEquals(TileSize.T256, TileSize.fromSize(256));
        assertEquals(TileSize.T512, TileSize.fromSize(512));
    }

    @Test
    void fromSizeRejectsUnknownSizes() {
        assertNull(TileSize.fromSize(0));
        assertNull(TileSize.fromSize(1));
        assertNull(TileSize.fromSize(48));
        assertNull(TileSize.fromSize(100));
        assertNull(TileSize.fromSize(1024));
    }

    @Test
    void isValidMatchesEnumeration() {
        assertTrue(TileSize.isValid(16));
        assertTrue(TileSize.isValid(32));
        assertTrue(TileSize.isValid(64));
        assertTrue(TileSize.isValid(128));
        assertTrue(TileSize.isValid(256));
        assertTrue(TileSize.isValid(512));
        assertFalse(TileSize.isValid(0));
        assertFalse(TileSize.isValid(48));
        assertFalse(TileSize.isValid(100));
        assertFalse(TileSize.isValid(-1));
    }
}
