package pl.perigee.voir.sender;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A headless / Robot-less sender is a start-up failure, not a mid-run crash.
 * These pin the messages; the exit itself lives in
 * {@link pl.perigee.voir.sender.Main#run} and is deliberately not exercised
 * (it would take the test JVM down with it).
 */
class SenderPreflightTest {

    @Test
    void missingDisplayMessageExplainsTheFix() {
        String message = pl.perigee.voir.sender.Main.missingDisplayMessage();

        assertTrue(message.contains("display"), message);
        assertTrue(message.contains("-sender"), "names the flag that needs it");
        assertTrue(message.contains("screen"), "says what is being shared");
        assertTrue(message.toLowerCase().contains("ssh"), "names the common cause");
    }

    @Test
    void missingRobotMessageNotesReadonlyDoesNotHelp() {
        String message = pl.perigee.voir.sender.Main.missingRobotMessage();

        assertTrue(message.contains("Robot"), message);
        assertTrue(message.contains("AWTException"), message);
        assertTrue(message.contains("-readonly"), message);
        assertTrue(message.contains("capture"), "capture (not input) is what fails");
    }

    @Test
    void missingDisplayMessageIsOneActionableBlock() {
        String message = pl.perigee.voir.sender.Main.missingDisplayMessage();
        String[] lines = message.strip().lines().toArray(String[]::new);

        assertTrue(lines.length >= 2 && lines.length <= 4, "short enough to read: " + lines.length);
        assertTrue(lines[0].startsWith("ERROR:"), "starts with the severity");
    }
}
