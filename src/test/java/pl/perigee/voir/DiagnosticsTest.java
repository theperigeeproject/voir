package pl.perigee.voir;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The DEBUG report is what the viewer shows; it must carry the live settings,
 * one line per loop, and must not contain protocol flags.
 */
class DiagnosticsTest {

    @BeforeEach
    void resetRegistry() {
        LoopRunner.resetHealthRegistry();
    }

    @Test
    void reportCarriesSettingsAndEveryLoop() {
        new GcLoopRunner(5000);
        new GcLoopRunner(5000);

        String report = Diagnostics.build();

        assertTrue(report.startsWith("VOIR SENDER DEBUG"), report);
        assertTrue(report.contains("codec="), report);
        assertTrue(report.contains("tile="), report);
        assertTrue(report.contains("quality="), report);
        assertTrue(report.contains("threads="), report);
        assertTrue(report.contains("intervals harvest="), report);
        assertTrue(report.contains("generation="), report);
        assertTrue(report.contains("transmitting="), report);
        assertTrue(report.contains("peerTimeout="), report);
        assertTrue(report.contains("lastPeerBytes="), report);
        assertTrue(report.contains("-- loops"), report);
        assertTrue(report.contains("gc alive=false"), report);
    }

    @Test
    void reportHasNoProtocolFlags() {
        String report = Diagnostics.build();
        assertFalse(report.contains("CAFEBABE"), "a flag in the text would break frame resync");
        assertFalse(report.contains("DEADBEEF"), "a flag in the text would break frame resync");
    }
}
