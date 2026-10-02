package dev.remotedesktop.viewer;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.border.EtchedBorder;

/**
 * A status bar (in the style of the classic Windows status bar) showing the
 * viewer's live stats: FPS, screen-update %, native resolution, scaled
 * resolution, cursor position, and tile size.
 *
 * <p>Refreshes on a timer. FPS counts full transmission cycles — i.e. the rate
 * of {@code FRM} frame-boundary messages in {@link ViewerMemory} — and is
 * smoothed with a recency-weighted moving average over the last 5 samples. The
 * screen-update % is the fraction of the tile grid that changed in the last
 * completed cycle ({@code lastFrameTiles / lastFrameTotalTiles}), also
 * smoothed over the last 5 samples.</p>
 */
public final class StatusBar extends JPanel {

    private static final int REFRESH_INTERVAL_MS = 250;
    private static final int SAMPLE_COUNT = 5;

    private final ViewerMemory memory = ViewerMemory.getInstance();

    private final JLabel fpsLabel = section();
    private final JLabel updateLabel = section();
    private final JLabel nativeLabel = section();
    private final JLabel scaledLabel = section();
    private final JLabel cursorLabel = section();
    private final JLabel tileLabel = section();

    /** FPS tracking state. */
    private long lastFrameVersion = 0;
    private long lastTimestamp = System.nanoTime();

    /** Recency-weighted moving averages for FPS and update %. */
    private final WeightedAverage fpsAverage = new WeightedAverage(SAMPLE_COUNT);
    private final WeightedAverage updateAverage = new WeightedAverage(SAMPLE_COUNT);

    public StatusBar() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEtchedBorder(EtchedBorder.LOWERED));
        setPreferredSize(new Dimension(0, 22));

        JPanel sections = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        sections.setOpaque(false);
        sections.add(fpsLabel);
        sections.add(updateLabel);
        sections.add(nativeLabel);
        sections.add(scaledLabel);
        sections.add(cursorLabel);
        sections.add(tileLabel);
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

        double updatePct = computeUpdatePercent();

        fpsAverage.add(fps);
        updateAverage.add(updatePct);

        int nativeW = memory.getNativeWidth().get();
        int nativeH = memory.getNativeHeight().get();
        int scaledW = memory.getDisplayWidth().get();
        int scaledH = memory.getDisplayHeight().get();
        int cursorX = memory.getCursorX().get();
        int cursorY = memory.getCursorY().get();
        int tileSize = memory.getTileSize().get();

        fpsLabel.setText(String.format("FPS: %.1f", fpsAverage.value()));
        updateLabel.setText(String.format("Update: %.0f%%", updateAverage.value()));
        nativeLabel.setText(String.format("Native: %dx%d", nativeW, nativeH));
        scaledLabel.setText(String.format("Scaled: %dx%d", scaledW, scaledH));
        cursorLabel.setText(String.format("Cursor: %d,%d", cursorX, cursorY));
        tileLabel.setText(String.format("Tile: %dpx", tileSize));
    }

    /**
     * Fraction (0-100) of the tile grid that changed in the last completed
     * transmission cycle. The denominator is captured at frame-boundary time
     * (see {@link ViewerMemory#getLastFrameTotalTiles()}) so a tile-size change
     * mid-stream can never make the ratio exceed 100%.
     */
    private double computeUpdatePercent() {
        int totalTiles = memory.getLastFrameTotalTiles().get();
        if (totalTiles <= 0) {
            return 0.0;
        }
        int changedTiles = memory.getLastFrameTiles().get();
        return 100.0 * changedTiles / totalTiles;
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
