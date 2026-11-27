package pl.perigee.voir;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LoopRunner must count its work, survive errors, and describe itself for the
 * DEBUG report. A loop that dies quietly was the whole reason this exists.
 */
class LoopRunnerHealthTest {

    /** Counts ticks; can be told to blow up once. */
    private static final class Probe extends LoopRunner {
        private final AtomicInteger ticks = new AtomicInteger();
        private volatile boolean explode;

        Probe(String name) {
            super(name, 5);
        }

        @Override
        protected void tick() {
            ticks.incrementAndGet();
            if (explode) {
                stop();
                throw new AssertionError("boom");
            }
        }
    }

    @BeforeEach
    void resetRegistry() {
        LoopRunner.resetHealthRegistry();
    }

    @Test
    void countsTicksAndReportsLiveness() throws Exception {
        Probe probe = new Probe("probe");
        assertFalse(probe.health().alive(), "not alive before run() starts");

        Thread t = new Thread(probe::run, "probe");
        t.setDaemon(true);
        t.start();

        TestSupport.awaitTrue("ticks accumulate", () -> probe.health().iterations() >= 3, 2000);
        assertTrue(probe.health().alive());
        assertEquals(0, probe.health().errors());

        probe.stop();
        TestSupport.awaitTrue("loop stops", () -> !probe.health().alive(), 2000);
    }

    @Test
    void survivesAnErrorAndRecordsIt() throws Exception {
        Probe probe = new Probe("exploding");
        probe.explode = true;

        Thread t = new Thread(probe::run, "exploding");
        t.setDaemon(true);
        t.start();
        t.join(2000);

        LoopRunner.Health health = probe.health();
        assertEquals(1, health.errors(), "AssertionError must be caught (Throwable, not Exception)");
        assertNotNull(health.lastError());
        assertTrue(health.lastError().contains("AssertionError"), health.lastError());
        assertTrue(health.lastErrorAt() > 0);
        assertFalse(health.alive(), "the probe stopped itself after the error");
    }

    @Test
    void snapshotListsRegisteredRunnersInOrder() {
        new Probe("first");
        new Probe("second");

        var names = LoopRunner.healthSnapshot().stream().map(LoopRunner.Health::name).toList();
        assertEquals(java.util.List.of("first", "second"), names);
    }

    @Test
    void nameIsNeverBlank() {
        LoopRunner anonymous = new LoopRunner(5) {
            @Override
            protected void tick() {
            }
        };
        assertFalse(anonymous.getName().isBlank(), "anonymous runners still get a name");
        assertEquals("gc", new GcLoopRunner(5000).getName());
    }
}
