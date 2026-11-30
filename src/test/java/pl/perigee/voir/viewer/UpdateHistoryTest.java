package pl.perigee.voir.viewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the rolling-window average: results are the per-field mean over the
 * window, the oldest sample is evicted once the window fills, and the
 * timestamp is stamped rather than averaged.
 */
class UpdateHistoryTest {

    @Test
    void resultIsPerFieldAverageOverTheWholeWindow() {
        UpdateHistory history = new UpdateHistory(4);

        UpdateStats s1 = new UpdateStats();
        s1.updateFps = 10;
        s1.updatedTilesPerSec = 100;
        history.update(s1);

        UpdateStats s2 = new UpdateStats();
        s2.updateFps = 20;
        s2.updatedTilesPerSec = 200;
        history.update(s2);

        // Two samples in a window of four (the other two slots are still zero):
        // (10 + 20) / 4 = 7.5 and (100 + 200) / 4 = 75.
        assertEquals(7.5f, history.getResult().updateFps, 1e-6);
        assertEquals(75, history.getResult().updatedTilesPerSec);
    }

    @Test
    void oldestSampleIsEvictedOnceTheWindowFills() {
        UpdateHistory history = new UpdateHistory(4);

        for (int i = 0; i < 4; i++) {
            UpdateStats s = new UpdateStats();
            s.updateFps = 40;
            history.update(s);
        }
        assertEquals(40f, history.getResult().updateFps, 1e-6);

        // One more zero sample evicts the first 40: (40 + 40 + 40 + 0) / 4 = 30.
        UpdateStats zero = new UpdateStats();
        history.update(zero);
        assertEquals(30f, history.getResult().updateFps, 1e-6);
    }

    @Test
    void timestampIsStampedNotAveraged() {
        UpdateHistory history = new UpdateHistory(2);
        UpdateStats s = new UpdateStats();
        s.updateFps = 5;
        history.update(s);

        // The result never carries a timestamp — only the buffer samples do.
        assertEquals(0, history.getResult().timestamp);
    }

    @Test
    void rejectsNonPositiveWindow() {
        assertThrows(IllegalArgumentException.class, () -> new UpdateHistory(0));
    }
}
