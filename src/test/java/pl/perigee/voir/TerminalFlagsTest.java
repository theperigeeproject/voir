package pl.perigee.voir;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The terminal viewer is opt-in and read-only; these are the flags that select it.
 */
class TerminalFlagsTest {

    @Test
    void terminalFlagDefaultsOff() {
        Main.Args args = Main.Args.parse(new String[]{"-viewer", "-client"});
        assertNotNull(args);
        assertFalse(args.terminal, "the Swing viewer stays the default");
        assertNull(args.chafaFormat, "no format override unless asked");
    }

    @Test
    void terminalFlagIsAccepted() {
        Main.Args args = Main.Args.parse(new String[]{"-viewer", "-client", "-terminal"});
        assertNotNull(args);
        assertTrue(args.terminal);
    }

    @Test
    void chafaFormatOverrideIsAccepted() {
        Main.Args args = Main.Args.parse(
                new String[]{"-viewer", "-client", "-terminal", "-chafaFormat", "sixel"});
        assertNotNull(args);
        assertEquals("sixel", args.chafaFormat);
    }

    @Test
    void chafaFormatWithoutValueIsRejected() {
        assertNull(Main.Args.parse(new String[]{"-viewer", "-client", "-chafaFormat"}));
    }

    @Test
    void terminalFlagsCombineWithConnectionFlags() {
        Main.Args args = Main.Args.parse(new String[]{"-viewer", "-client", "-host", "10.0.0.5",
                "-port", "5070", "-terminal", "-chafaFormat", "symbols", "-peerTimeout", "5000"});
        assertNotNull(args);
        assertEquals("10.0.0.5", args.host);
        assertEquals(5070, args.port);
        assertEquals(5000, args.peerTimeoutMs);
        assertTrue(args.terminal);
        assertEquals("symbols", args.chafaFormat);
    }
}
