package pl.perigee.voir.viewer.terminal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A missing painter is a start-up failure, not a per-frame one. These pin the
 * message; the exit itself lives in {@link TerminalMain#run} and is deliberately
 * not exercised (it would take the test JVM down with it).
 */
class TerminalPreflightTest {

    @Test
    void missingChafaMessageExplainsTheFix() {
        String message = TerminalMain.missingChafaMessage();

        assertTrue(message.contains("chafa"), message);
        assertTrue(message.contains("PATH"), message);
        assertTrue(message.contains("-terminal"), "names the flag that needs it");
        assertTrue(message.contains("Swing"), "offers the alternative");
        assertTrue(message.toLowerCase().contains("install"), "says what to do about it");
    }

    @Test
    void missingChafaMessageIsOneActionableBlock() {
        String message = TerminalMain.missingChafaMessage();
        String[] lines = message.strip().lines().toArray(String[]::new);

        assertTrue(lines.length >= 2 && lines.length <= 4, "short enough to read: " + lines.length);
        assertTrue(lines[0].startsWith("ERROR:"), "starts with the severity");
    }

    @Test
    void missingTerminalMessageExplainsTheFix() {
        String message = TerminalMain.missingTerminalMessage();

        assertTrue(message.contains("terminal"), message);
        assertTrue(message.contains("TTY"), message);
        assertTrue(message.contains("-t"), "names the ssh -t workaround");
        assertTrue(message.contains("-terminal"), "names the flag that needs it");
    }

    @Test
    void missingTerminalMessageIsOneActionableBlock() {
        String message = TerminalMain.missingTerminalMessage();
        String[] lines = message.strip().lines().toArray(String[]::new);

        assertTrue(lines.length >= 2 && lines.length <= 4, "short enough to read: " + lines.length);
        assertTrue(lines[0].startsWith("ERROR:"), "starts with the severity");
    }
}
