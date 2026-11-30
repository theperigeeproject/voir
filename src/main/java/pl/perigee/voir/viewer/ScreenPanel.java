package pl.perigee.voir.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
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

    /** Per-metric stat colours (shared by the captions and their graphs). */
    private static final Color STATS_RED = new Color(255, 70, 70);
    private static final Color STATS_ORANGE = new Color(255, 150, 0);
    private static final Color STATS_YELLOW = new Color(255, 255, 0);
    private static final Color STATS_TEAL = new Color(0, 200, 200);
    private static final Color STATS_VIOLET = new Color(190, 100, 255);
    private static final Color STATS_BROWN = new Color(180, 110, 50);

    /** Stats graph HUD dimensions (as fractions of the panel). */
    private static final double GRAPH_WIDTH_FRACTION = 0.25;
    private static final double GRAPH_HEIGHT_FRACTION = 0.50;
    private static final int GRAPH_GAP = 4;
    private static final int GRAPH_MARGIN = 8;

    /** Text overlay position (top-left) and line spacing. */
    private static final int TEXT_MARGIN = 8;

    /** How long the updated-region overlay lingers after a frame completes. */
    private static final long REGION_FLASH_MS = 300;

    /** Translucent red drawn over regions updated in the latest frame. */
    private static final Color REGION_COLOR = new Color(255, 0, 0, 48);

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
        drawUpdateRegions(g2);
    }

    /**
     * Overlays the regions updated in the latest frame with a translucent red
     * flash, so an active screen shows continuously-updating rectangles and an
     * idle screen shows nothing. Only draws while the View-menu toggle is on
     * and within {@link #REGION_FLASH_MS} of the frame boundary.
     */
    private void drawUpdateRegions(Graphics2D g2) {
        if (!memory.getShowUpdateRegions().get()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - memory.getLastFrameCompletedMs().get() > REGION_FLASH_MS) {
            return;
        }
        List<Rectangle> regions = memory.getLastUpdatedRegions().get();
        if (regions.isEmpty()) {
            return;
        }
        g2.setColor(REGION_COLOR);
        for (Rectangle r : regions) {
            int x = (int) Math.round(offsetX + r.x * scale);
            int y = (int) Math.round(offsetY + r.y * scale);
            int w = Math.max(1, (int) Math.round(r.width * scale));
            int h = Math.max(1, (int) Math.round(r.height * scale));
            g2.fillRect(x, y, w, h);
        }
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
        lastFrameVersion = version;
        lastStatsTimestamp = now;

        int updatedTiles = memory.getLastFrameTiles().get();
        long frameBytes = memory.getLastFrameBytes().get();

        UpdateStats s = new UpdateStats();
        s.updateMs = fps > 0 ? (int) Math.round(1000.0 / fps) : 0;
        s.updateFps = (float) fps;
        s.updatedTileCount = updatedTiles;
        s.updatedTilesPerSec = (int) Math.round(updatedTiles * fps);
        s.maxTiles = updatedTiles;
        s.trafficPerUpdate = frameBytes;
        s.trafficPerSec = (float) (frameBytes * fps);
        s.trafficPerTile = updatedTiles > 0 ? (float) frameBytes / updatedTiles : 0f;

        statsHistory.update(s);
    }

    /** Draws the rolling stats history as a HUD of line graphs (top-right). */
    private void drawStats(Graphics2D g2) {
        if (!memory.getShowStats().get()) {
            return;
        }
        drawStatsText(g2);
        drawStatsGraphs(g2);
    }

    /** Draws the current result (averages) as text, one field per line (top-left). */
    private void drawStatsText(Graphics2D g2) {
        UpdateStats r = statsHistory.getResult();
        g2.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int lineHeight = fm.getHeight();

        String[] lines = {
                "updateMs " + r.updateMs + "ms",
                "updateFps " + String.format("%.2f", r.updateFps) + " f/s",
                "updatedTileCount " + r.updatedTileCount,
                "updatedTilesPerSec " + r.updatedTilesPerSec,
                "maxTiles " + r.maxTiles,
                "trafficPerUpdate " + formatTraffic(r.trafficPerUpdate, false),
                "trafficPerSec " + formatTraffic(r.trafficPerSec, true),
                "trafficPerTile " + formatTraffic(r.trafficPerTile, false),
        };
        Color[] colors = {
                STATS_RED, STATS_RED, STATS_ORANGE, STATS_YELLOW,
                STATS_COLOR, STATS_TEAL, STATS_VIOLET, STATS_BROWN,
        };

        // One black panel sized to the widest caption, so the values never sit
        // on a bright frame background.
        int pad = 4;
        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, fm.stringWidth(line));
        }
        g2.setColor(Color.BLACK);
        g2.fillRect(TEXT_MARGIN, TEXT_MARGIN, maxW + 2 * pad, lines.length * lineHeight + 2 * pad);

        int x = TEXT_MARGIN + pad;
        int y = TEXT_MARGIN + pad + fm.getAscent();
        for (int i = 0; i < lines.length; i++) {
            g2.setColor(colors[i]);
            g2.drawString(lines[i], x, y);
            y += lineHeight;
        }
    }

    /**
     * Formats a byte count for the stats captions: integer bytes below 10 KB,
     * {@code #0.00 kB} below 10 MB, {@code #0.00 MB} beyond. The {@code perSecond}
     * variant appends {@code /s} to the unit.
     */
    static String formatTraffic(float bytes, boolean perSecond) {
        String unit = perSecond ? "/s" : "";
        if (bytes < 10_000f) {
            return (long) bytes + " B" + unit;
        }
        if (bytes < 10_000_000f) {
            return String.format("%.2f kB%s", bytes / 1000.0, unit);
        }
        return String.format("%.2f MB%s", bytes / 1_000_000.0, unit);
    }

    /** Draws the rolling stats history as six stacked line graphs (top-right). */
    private void drawStatsGraphs(Graphics2D g2) {
        List<UpdateStats> samples = statsHistory.getSamples();
        int n = samples.size();

        List<Float> updateMs = new ArrayList<>(n);
        List<Float> updatedTileCount = new ArrayList<>(n);
        List<Float> updatedTilesPerSec = new ArrayList<>(n);
        List<Float> trafficPerUpdate = new ArrayList<>(n);
        List<Float> trafficPerSec = new ArrayList<>(n);
        List<Float> trafficPerTile = new ArrayList<>(n);

        // Iterate oldest -> newest so time flows left to right.
        for (int i = n - 1; i >= 0; i--) {
            UpdateStats s = samples.get(i);
            updateMs.add((float) s.updateMs);
            updatedTileCount.add((float) s.updatedTileCount);
            updatedTilesPerSec.add((float) s.updatedTilesPerSec);
            trafficPerUpdate.add(s.trafficPerUpdate);
            trafficPerSec.add(s.trafficPerSec);
            trafficPerTile.add(s.trafficPerTile);
        }

        int graphW = (int) (getWidth() * GRAPH_WIDTH_FRACTION);
        int totalH = (int) (getHeight() * GRAPH_HEIGHT_FRACTION);
        int graphH = Math.max(1, (totalH - 5 * GRAPH_GAP) / 6);

        int x = getWidth() - GRAPH_MARGIN - graphW;
        int y = GRAPH_MARGIN;

        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_RED, updateMs);
        y += graphH + GRAPH_GAP;
        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_ORANGE, updatedTileCount);
        y += graphH + GRAPH_GAP;
        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_YELLOW, updatedTilesPerSec);
        y += graphH + GRAPH_GAP;
        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_TEAL, trafficPerUpdate);
        y += graphH + GRAPH_GAP;
        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_VIOLET, trafficPerSec);
        y += graphH + GRAPH_GAP;
        GraphPainter.paint(g2, new Rectangle(x, y, graphW, graphH), STATS_BROWN, trafficPerTile);
    }
}
