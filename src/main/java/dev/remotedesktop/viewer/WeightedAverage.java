package dev.remotedesktop.viewer;

import java.util.Arrays;

/**
 * A fixed-size moving average that weights recent samples more heavily than
 * older ones.
 *
 * <p>Samples are stored in chronological order (oldest first). The newest
 * sample carries the largest weight, decaying linearly down to the oldest, so
 * the average tracks the latest trend instead of lagging on stale values.</p>
 */
public final class WeightedAverage {

    private final double[] samples;
    private int filled = 0;

    public WeightedAverage(int window) {
        if (window < 1) {
            throw new IllegalArgumentException("window must be >= 1");
        }
        this.samples = new double[window];
    }

    /** Adds a sample, evicting the oldest once the window is full. */
    public void add(double value) {
        System.arraycopy(samples, 1, samples, 0, samples.length - 1);
        samples[samples.length - 1] = value;
        if (filled < samples.length) {
            filled++;
        }
    }

    /**
     * The weighted average of the samples recorded so far. Weights are
     * {@code 1..filled} (newest = {@code filled}), so the most recent sample
     * dominates.
     */
    public double value() {
        if (filled == 0) {
            return 0.0;
        }
        double weightedSum = 0.0;
        double weightSum = 0.0;
        int start = samples.length - filled;
        for (int i = start; i < samples.length; i++) {
            double w = i - start + 1;
            weightedSum += samples[i] * w;
            weightSum += w;
        }
        return weightedSum / weightSum;
    }

    /** Clears all recorded samples. */
    public void reset() {
        filled = 0;
        Arrays.fill(samples, 0.0);
    }
}
