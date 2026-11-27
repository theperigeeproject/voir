package pl.perigee.voir.viewer.terminal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Format selection must not guess. A wrong sixel guess renders nothing at all,
 * which is indistinguishable from "the remote screen is black" — the failure the
 * env-var heuristic produced in real use.
 */
class ChafaFormatTest {

    @Test
    void defaultsToSymbols() {
        // No VOIR_CHAFA_FORMAT in the test environment, so this is the default path.
        assertEquals("symbols", new ChafaPainter(null).format());
        assertEquals("symbols", ChafaPainter.detectFormat());
    }

    @Test
    void explicitFormatWins() {
        assertEquals("sixel", new ChafaPainter("sixel").format());
        assertEquals("kitty", new ChafaPainter("kitty").format());
        assertEquals("symbols", new ChafaPainter("symbols").format());
    }

    @Test
    void blankFormatFallsBackToTheDefault() {
        assertEquals("symbols", new ChafaPainter("   ").format());
        assertEquals("symbols", new ChafaPainter("").format());
    }

    @Test
    void nameCarriesTheFormatForTheStatusLine() {
        assertEquals("chafa/symbols", new ChafaPainter(null).name());
        assertEquals("chafa/sixel", new ChafaPainter("sixel").name());
    }
}
