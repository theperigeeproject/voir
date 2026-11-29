package pl.perigee.voir.viewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A headless GUI viewer is a start-up failure. This pins the message; the exit
 * itself lives in {@link pl.perigee.voir.viewer.Main#run} and is deliberately
 * not exercised (it would take the test JVM down with it).
 */
class ViewerPreflightTest {

    @Test
    void missingDisplayMessageOffersTheTerminalAlternative() {
        String message = pl.perigee.voir.viewer.Main.missingDisplayMessage();

        assertTrue(message.contains("display"), message);
        assertTrue(message.contains("-terminal"), "names the read-only fallback");
        assertTrue(message.contains("window"), "says what cannot open");
    }

    @Test
    void missingDisplayMessageIsOneActionableBlock() {
        String message = pl.perigee.voir.viewer.Main.missingDisplayMessage();
        String[] lines = message.strip().lines().toArray(String[]::new);

        assertTrue(lines.length >= 2 && lines.length <= 4, "short enough to read: " + lines.length);
        assertTrue(lines[0].startsWith("ERROR:"), "starts with the severity");
    }
}
