package pl.perigee.voir.viewer;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.border.EtchedBorder;

/**
 * Lower status bar: live performance metrics for the incoming stream.
 *
 * <p>Refreshes on a timer. FPS counts full transmission cycles — the rate of
 * {@code FRM} frame-boundary messages — smoothed over the last 5 samples. The
 * remaining metrics derive from the most recently completed frame: updated-tile
 * count and its percentage of the grid, bytes per frame, bytes per second
 * (frame bytes x fps), bytes per updated tile, and the per-tile update time.</p>
 */
public final class StatusBar extends JPanel {

    private static final int REFRESH_INTERVAL_MS = 250;
    private static final int SAMPLE_COUNT = 5;

    /** Byte threshold at which a size switches from integer bytes to kB. */
    private static final double KB_THRESHOLD = 10_000.0;

    private final ViewerMemory memory = ViewerMemory.getInstance();

    private final JLabel fpsLabel = section();
    private final JLabel updateLabel = section();
    private final JLabel trafficFrameLabel = section();
    private final JLabel trafficRateLabel = section();
    private final JLabel trafficTileLabel = section();
    private final JLabel tileTimeLabel = section();

    /** FPS tracking state. */
    private long lastFrameVersion = 0;
    private long lastTimestamp = System.nanoTime();

    /** Recency-weighted moving average for FPS. */
    private final WeightedAverage fpsAverage = new WeightedAverage(SAMPLE_COUNT);

    public StatusBar() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEtchedBorder(EtchedBorder.LOWERED));
        setPreferredSize(new Dimension(0, 22));

        JPanel sections = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        sections.setOpaque(false);
        sections.add(fpsLabel);
        sections.add(updateLabel);
        sections.add(trafficFrameLabel);
        sections.add(trafficRateLabel);
        sections.add(trafficTileLabel);
        sections.add(tileTimeLabel);
        add(sections, BorderLayout.WEST);

        Timer timer = new Timer(REFRESH_INTERVAL_MS, e -> refresh());
        timer.start();
    }

    private void refresh() {
        long now = System.nanoTime();
        long version = memory.getFrameVersion().get();
        double seconds = (now - lastTimestamp) / 1_000_000_000.0;
        double fps = seconds > 0 ? (version - lastFrameVersion) / seconds : 0.0;
        lastFrameVersion = version;
        lastTimestamp = now;

        fpsAverage.add(fps);
        double smoothFps = fpsAverage.value();
        double frameMs = smoothFps > 0 ? 1000.0 / smoothFps : 0.0;

        int updatedTiles = memory.getLastFrameTiles().get();
        int totalTiles = memory.getLastFrameTotalTiles().get();
        double updatePct = totalTiles > 0 ? 100.0 * updatedTiles / totalTiles : 0.0;

        long frameBytes = memory.getLastFrameBytes().get();
        double bytesPerTile = updatedTiles > 0 ? (double) frameBytes / updatedTiles : 0.0;
        double tileTimeMs = updatedTiles > 0 ? frameMs / updatedTiles : 0.0;

        fpsLabel.setText(String.format("%.0fms (%.1ffps)", frameMs, smoothFps));
        updateLabel.setText(String.format("%d (%.0f%%)", updatedTiles, updatePct));
        trafficFrameLabel.setText("Frame: " + formatBytes(frameBytes));
        trafficRateLabel.setText("Rate: " + formatRate(frameBytes * smoothFps));
        trafficTileLabel.setText("Tile: " + formatBytes(bytesPerTile));
        tileTimeLabel.setText(String.format("TileTime: %.1fms", tileTimeMs));
    }

    /**
     * Formats a byte count: integer bytes below {@link #KB_THRESHOLD}, otherwise
     * kB with two decimals.
     */
    static String formatBytes(double bytes) {
        if (bytes < KB_THRESHOLD) {
            return (long) bytes + " B";
        }
        return String.format("%.2f kB", bytes / 1000.0);
    }

    /** Formats a byte rate (per second) the same way as {@link #formatBytes}. */
    private static String formatRate(double bytesPerSec) {
        if (bytesPerSec < KB_THRESHOLD) {
            return (long) bytesPerSec + " B/s";
        }
        return String.format("%.2f kB/s", bytesPerSec / 1000.0);
    }

    private static JLabel section() {
        JLabel label = new JLabel();
        label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEtchedBorder(EtchedBorder.LOWERED),
                BorderFactory.createEmptyBorder(2, 6, 2, 6)));
        label.setForeground(Color.BLACK);
        return label;
    }
}
