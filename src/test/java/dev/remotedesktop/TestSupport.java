package dev.remotedesktop;

import dev.remotedesktop.sender.InputExecutor;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.fail;

/** Shared helpers for end-to-end tests. */
public final class TestSupport {

    private TestSupport() {
    }

    /** Starts each runner on its own daemon thread. */
    public static void startThreads(LoopRunner... runners) {
        for (LoopRunner r : runners) {
            Thread t = new Thread(r::run, "test-" + r.getClass().getSimpleName());
            t.setDaemon(true);
            t.start();
        }
    }

    /** Polls {@code cond} until it is true or the timeout elapses (then fails). */
    public static void awaitTrue(String what, BooleanSupplier cond, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (cond.getAsBoolean()) {
                return;
            }
            Thread.sleep(10);
        }
        fail("timed out waiting for " + what);
    }

    /** Returns a currently-free TCP port (best effort). */
    public static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    /** Records every input call as a human-readable string. */
    public static final class RecordingInputExecutor implements InputExecutor {
        public final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public void mouseMove(int x, int y) {
            calls.add("move " + x + ":" + y);
        }

        @Override
        public void mousePress(int mask) {
            calls.add("press " + mask);
        }

        @Override
        public void mouseRelease(int mask) {
            calls.add("release " + mask);
        }

        @Override
        public void mouseWheel(int amount) {
            calls.add("wheel " + amount);
        }

        @Override
        public void keyPress(int vk) {
            calls.add("keyPress " + vk);
        }

        @Override
        public void keyRelease(int vk) {
            calls.add("keyRelease " + vk);
        }
    }
}
