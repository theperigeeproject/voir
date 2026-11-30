package pl.perigee.voir.viewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the traffic caption formatting: integer bytes below 10 KB, kB with two
 * decimals up to 10 MB, MB beyond, with an optional per-second suffix.
 */
class ScreenPanelTest {

    @Test
    void formatsBytesBelowThresholdAsInteger() {
        assertEquals("0 B", ScreenPanel.formatTraffic(0f, false));
        assertEquals("9999 B", ScreenPanel.formatTraffic(9999f, false));
    }

    @Test
    void formatsKilobytesBetweenThresholds() {
        assertEquals("10.00 kB", ScreenPanel.formatTraffic(10_000f, false));
        assertEquals("12.35 kB", ScreenPanel.formatTraffic(12_345f, false));
        assertEquals("9999.99 kB", ScreenPanel.formatTraffic(9_999_990f, false));
    }

    @Test
    void formatsMegabytesBeyondUpperThreshold() {
        assertEquals("10.00 MB", ScreenPanel.formatTraffic(10_000_000f, false));
        assertEquals("15.00 MB", ScreenPanel.formatTraffic(15_000_000f, false));
    }

    @Test
    void appendsPerSecondSuffix() {
        assertEquals("500 B/s", ScreenPanel.formatTraffic(500f, true));
        assertEquals("12.34 kB/s", ScreenPanel.formatTraffic(12_340f, true));
        assertEquals("15.00 MB/s", ScreenPanel.formatTraffic(15_000_000f, true));
    }
}
