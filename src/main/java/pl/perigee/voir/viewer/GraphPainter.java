package pl.perigee.voir.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/**
 * Paints a minimal line graph into a rectangle.
 *
 * <p>Black fill, samples scaled to a 1.1x range and connected left-to-right,
 * framed with a 1px white border drawn inside the area. No axes, no labels —
 * just the shape of the data.</p>
 */
public final class GraphPainter {

    /** Thickness of the white frame, in pixels. */
    private static final float FRAME_STROKE = 1f;

    private GraphPainter() {
    }

    /**
     * @param g     target graphics
     * @param area  rectangle the graph is drawn into
     * @param color colour of the data line
     * @param data  samples; the first element is drawn at the left edge and the
     *              last at the right edge
     */
    public static void paint(Graphics2D g, Rectangle area, Color color, List<Float> data) {
        g.setColor(Color.BLACK);
        g.fillRect(area.x, area.y, area.width, area.height);

        // Plot region sits inside the frame.
        int left = area.x + (int) FRAME_STROKE;
        int top = area.y + (int) FRAME_STROKE;
        int plotW = area.width - 2 * (int) FRAME_STROKE;
        int plotH = area.height - 2 * (int) FRAME_STROKE;

        if (data != null && !data.isEmpty()) {
            float max = 0f;
            for (Float v : data) {
                float f = v == null ? 0f : v;
                if (f > max) {
                    max = f;
                }
            }
            double range = max * 1.1;
            if (range <= 0) {
                range = 1.0;
            }

            g.setColor(color);
            int n = data.size();
            int prevX = 0;
            int prevY = 0;
            for (int i = 0; i < n; i++) {
                int x = n == 1 ? left + plotW / 2 : left + i * plotW / (n - 1);
                float v = data.get(i) == null ? 0f : data.get(i);
                int y = top + plotH - (int) Math.round(v / range * plotH);
                if (i == 0) {
                    prevX = x;
                    prevY = y;
                } else {
                    g.drawLine(prevX, prevY, x, y);
                    prevX = x;
                    prevY = y;
                }
            }
        }

        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(FRAME_STROKE));
        g.drawRect(area.x + 1, area.y + 1, area.width - 2, area.height - 2);
    }
}
