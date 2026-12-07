package pl.perigee.voir;

import pl.perigee.voir.sender.InputExecutor;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.fail;

/** Shared helpers for end-to-end tests. */
public final class TestSupport {

    private TestSupport() {
    }

    /** Starts each runner on its own daemon thread and returns the threads. */
    public static List<Thread> startThreads(LoopRunner... runners) {
        List<Thread> threads = new ArrayList<>();
        for (LoopRunner r : runners) {
            Thread t = new Thread(r::run, "test-" + r.getClass().getSimpleName());
            t.setDaemon(true);
            t.start();
            threads.add(t);
        }
        return threads;
    }

    /**
     * Waits for stopped runners to finish. Tests share the memory singletons, so a
     * loop still handling its last message would leak into the next test.
     */
    public static void joinThreads(List<Thread> threads) throws InterruptedException {
        for (Thread t : threads) {
            t.join(5000);
            if (t.isAlive()) {
                fail(t.getName() + " did not stop");
            }
        }
        threads.clear();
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

    /**
     * Drains an input stream into {@code sink} on a daemon thread, using
     * available() so a silent stream never blocks the pump.
     */
    public static Thread pump(java.io.InputStream in, java.util.function.Consumer<byte[]> sink) {
        Thread t = new Thread(() -> {
            byte[] buf = new byte[65536];
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    int available = in.available();
                    if (available > 0) {
                        int read = in.read(buf, 0, Math.min(available, buf.length));
                        if (read == -1) {
                            return;
                        }
                        if (read > 0) {
                            sink.accept(java.util.Arrays.copyOf(buf, read));
                        }
                    } else {
                        Thread.sleep(10);
                    }
                }
            } catch (Exception ignored) {
                // Stream closed: the pump is done.
            }
        }, "test-pump");
        t.setDaemon(true);
        t.start();
        return t;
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
