package pl.perigee.voir.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Paints the latest composed image from {@link ViewerMemory}, scaled to fit,
 * and draws the remote cursor as an X overlay.
 *
 * <p>The local (native) cursor is left visible; the X marks the remote
 * pointer's position. Also exposes {@link #toImageCoords(Point)} to convert
 * panel coordinates into image (display-space) coordinates.</p>
 */
public final class ScreenPanel extends JPanel {

    private static final int REPAINT_INTERVAL_MS = 30;
    private static final int CURSOR_RADIUS = 8;

    /** Stats sampling cadence. */
    private static final int STATS_INTERVAL_MS = 250;

    /** Stats rolling-window length (samples). */
    private static final int STATS_WINDOW = 50;

    /** Colour of the stats overlay text. */
    private static final Color STATS_COLOR = new Color(0, 255, 0);

    private final ViewerMemory memory = ViewerMemory.getInstance();

    /** Rolling window backing the on-canvas stats overlay. */
    private final UpdateHistory statsHistory = new UpdateHistory(STATS_WINDOW);

    /** FPS tracking state (frame-version delta across stats ticks). */
    private long lastFrameVersion = 0;
    private long lastStatsTimestamp = System.nanoTime();

    // Image-to-panel transform, updated on each paint.
    private double scale = 1.0;
    private int offsetX = 0;
    private int offsetY = 0;

    public ScreenPanel() {
        setPreferredSize(new Dimension(1024, 768));
        setBackground(Color.BLACK);
        setFocusable(true);
        // TAB (and Shift+TAB) are focus-traversal keys by default, so Swing's
        // KeyboardFocusManager consumes them before our KeyListener sees them.
        // Disable traversal here so TAB is delivered as a normal key event.
        setFocusTraversalKeysEnabled(false);
        setDoubleBuffered(true);

        Timer timer = new Timer(REPAINT_INTERVAL_MS, e -> repaint());
        timer.start();

        Timer statsTimer = new Timer(STATS_INTERVAL_MS, e -> sampleStats());
        statsTimer.start();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        BufferedImage image = memory.getComposedImage().get();
        if (image == null) {
            return;
        }

        int panelW = getWidth();
        int panelH = getHeight();
        int imageW = image.getWidth();
        int imageH = image.getHeight();

        scale = Math.min((double) panelW / imageW, (double) panelH / imageH);
        int drawW = (int) Math.round(imageW * scale);
        int drawH = (int) Math.round(imageH * scale);
        offsetX = (panelW - drawW) / 2;
        offsetY = (panelH - drawH) / 2;

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(image, offsetX, offsetY, drawW, drawH, null);

        drawCursor(g2, imageW, imageH);
        drawStats(g2);
    }

    /** Draws the remote cursor as an X at its display-space position. */
    private void drawCursor(Graphics2D g2, int imageW, int imageH) {
        int nativeW = memory.getNativeWidth().get();
        int nativeH = memory.getNativeHeight().get();
        if (nativeW <= 0 || nativeH <= 0) {
            return;
        }

        double cx = (double) memory.getCursorX().get() * imageW / nativeW;
        double cy = (double) memory.getCursorY().get() * imageH / nativeH;
        int px = (int) Math.round(offsetX + cx * scale);
        int py = (int) Math.round(offsetY + cy * scale);

        g2.setColor(Color.RED);
        g2.setStroke(new BasicStroke(2f));
        g2.drawLine(px - CURSOR_RADIUS, py - CURSOR_RADIUS, px + CURSOR_RADIUS, py + CURSOR_RADIUS);
        g2.drawLine(px - CURSOR_RADIUS, py + CURSOR_RADIUS, px + CURSOR_RADIUS, py - CURSOR_RADIUS);
    }

    /** Converts a panel-space point into image (display-space) coordinates. */
    public Point toImageCoords(Point panelPoint) {
        int imageX = (int) Math.round((panelPoint.x - offsetX) / scale);
        int imageY = (int) Math.round((panelPoint.y - offsetY) / scale);
        return new Point(imageX, imageY);
    }

    /**
     * Samples the current {@link ViewerMemory} state into an {@link UpdateStats}
     * and feeds it into the rolling window. Runs on the stats timer regardless
     * of whether the overlay is visible, so the window stays warm.
     */
    private void sampleStats() {
        long now = System.nanoTime();
        long version = memory.getFrameVersion().get();
        double seconds = (now - lastStatsTimestamp) / 1_000_000_000.0;
        double fps = seconds > 0 ? (version - lastFrameVersion) / seconds : 0.0;
        long frames = version - lastFrameVersion;
        lastFrameVersion = version;
        lastStatsTimestamp = now;

        int updatedTiles = memory.getLastFrameTiles().get();
        long frameBytes = memory.getLastFrameBytes().get();

        UpdateStats s = new UpdateStats();
        s.updateMs = fps > 0 ? (int) Math.round(1000.0 / fps) : 0;
        s.updateFps = (float) fps;
        s.updateFrameCount = (int) frames;
        s.updateTilesPerSec = (int) Math.round(updatedTiles * fps);
        s.updateMaxTiles = updatedTiles;
        s.trafficPerUpdate = frameBytes;
        s.trafficPerSec = (float) (frameBytes * fps);
        s.trafficPerTile = updatedTiles > 0 ? (float) frameBytes / updatedTiles : 0f;

        statsHistory.update(s);
    }

    /** Draws the rolling stats overlay (one field per line) when enabled. */
    private void drawStats(Graphics2D g2) {
        if (!memory.getShowStats().get()) {
            return;
        }
        UpdateStats r = statsHistory.getResult();
        g2.setColor(STATS_COLOR);
        g2.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        int x = 8;
        int lineHeight = g2.getFontMetrics().getHeight();
        int y = 8 + lineHeight;
        String[] lines = {
                "updateMs        " + r.updateMs,
                "updateFps       " + r.updateFps,
                "updateFrameCount" + r.updateFrameCount,
                "updateTilesPerSec " + r.updateTilesPerSec,
                "updateMaxTiles   " + r.updateMaxTiles,
                "trafficPerUpdate " + r.trafficPerUpdate,
                "trafficPerSec   " + r.trafficPerSec,
                "trafficPerTile  " + r.trafficPerTile,
        };
        for (String line : lines) {
            g2.drawString(line, x, y);
            y += lineHeight;
        }
    }
}
