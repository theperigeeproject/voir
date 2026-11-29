package pl.perigee.voir.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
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

    /** How long the updated-region overlay lingers after a frame completes. */
    private static final long REGION_FLASH_MS = 300;

    /** Translucent red drawn over regions updated in the latest frame. */
    private static final Color REGION_COLOR = new Color(255, 0, 0, 48);

    private final ViewerMemory memory = ViewerMemory.getInstance();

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
}
