package dev.remotedesktop.sender;

import java.awt.image.BufferedImage;
import java.util.Comparator;

/**
 * Compares two {@link BufferedImage}s for pixel equality.
 *
 * <p>Returns {@code 0} when the images are identical (same dimensions and
 * identical ARGB pixels), a non-zero value otherwise.</p>
 */
public final class BufferedImageComparator implements Comparator<BufferedImage> {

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
        int w = a.getWidth();
        int h = a.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    return -1;
                }
            }
        }
        return 0;
    }
}
