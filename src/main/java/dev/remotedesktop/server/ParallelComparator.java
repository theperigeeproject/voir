package dev.remotedesktop.server;

import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Compares two {@link BufferedImage}s for pixel equality using 4 threads.
 *
 * <p>The image is split into 4 horizontal quarters, each compared by its own
 * thread. Returns {@code 0} when the images are identical, non-zero otherwise.
 * Threads are created per comparison and terminate when it completes.</p>
 */
public final class ParallelComparator implements Comparator<BufferedImage> {

    private static final int THREADS = 4;

    @Override
    public int compare(BufferedImage a, BufferedImage b) {
        if (a == b) {
            return 0;
        }
        if (a == null || b == null) {
            return -1;
        }
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            return -1;
        }

        int width = a.getWidth();
        int height = a.getHeight();
        AtomicBoolean different = new AtomicBoolean(false);

        Thread[] threads = new Thread[THREADS];
        for (int i = 0; i < THREADS; i++) {
            final int fromY = i * height / THREADS;
            final int toY = (i + 1) * height / THREADS;
            threads[i] = new Thread(() -> compareBand(a, b, width, fromY, toY, different),
                    "image-compare-" + i);
            threads[i].start();
        }

        for (Thread t : threads) {
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return -1;
            }
        }

        return different.get() ? -1 : 0;
    }

    private static void compareBand(BufferedImage a, BufferedImage b, int width,
                                    int fromY, int toY, AtomicBoolean different) {
        for (int y = fromY; y < toY && !different.get(); y++) {
            for (int x = 0; x < width; x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    different.set(true);
                    return;
                }
            }
        }
    }
}
