package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.Command;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pure helpers behind the status bars: byte-count formatting (the kB switch at
 * 10 KB) and codec display names.
 */
class StatusBarTest {

    @Test
    void formatsBytesBelowThresholdAsInteger() {
        assertEquals("0 B", StatusBar.formatBytes(0));
        assertEquals("9999 B", StatusBar.formatBytes(9999));
    }

    @Test
    void formatsBytesAtAndAboveThresholdAsKilobytes() {
        assertEquals("10.00 kB", StatusBar.formatBytes(10_000));
        assertEquals("15.00 kB", StatusBar.formatBytes(15_000));
    }

    @Test
    void codecNamesAreHumanReadable() {
        assertEquals("JPEG", SettingsBar.codecName(Command.Codec.JPG));
        assertEquals("PNG", SettingsBar.codecName(Command.Codec.PNG));
        assertEquals("Mixed (size)", SettingsBar.codecName(Command.Codec.MIXED_SIZE));
        assertEquals("Mixed (speed)", SettingsBar.codecName(Command.Codec.MIXED_TIME));
    }
}
