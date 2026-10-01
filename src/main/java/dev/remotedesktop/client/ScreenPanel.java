package dev.remotedesktop.client;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Paints the latest composed image from {@link ClientMemory}, scaled to fit.
 *
 * <p>Also exposes {@link #toImageCoords(Point)} to convert panel coordinates
 * into image (display-space) coordinates, used by the input handler.</p>
 */
public final class ScreenPanel extends JPanel {

    private static final int REPAINT_INTERVAL_MS = 30;

    private final ClientMemory memory = ClientMemory.getInstance();

    // Image-to-panel transform, updated on each paint.
    private double scale = 1.0;
    private int offsetX = 0;
    private int offsetY = 0;

    public ScreenPanel() {
        setPreferredSize(new Dimension(1024, 768));
        setBackground(java.awt.Color.BLACK);
        setFocusable(true);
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
    }

    /** Converts a panel-space point into image (display-space) coordinates. */
    public Point toImageCoords(Point panelPoint) {
        int imageX = (int) Math.round((panelPoint.x - offsetX) / scale);
        int imageY = (int) Math.round((panelPoint.y - offsetY) / scale);
        return new Point(imageX, imageY);
    }
}
