package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.Command;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.border.EtchedBorder;

/**
 * Upper status bar: sender settings and static display information.
 *
 * <p>The sender settings (codec, threads, quality, intervals) are not broadcast,
 * so this mirrors the values the viewer last requested via the Settings menu.
 * Resolution, tile size, cursor position, and the derived ratio / tile count
 * come from {@link ViewerMemory} live.</p>
 */
public final class SettingsBar extends JPanel {

    private static final int REFRESH_INTERVAL_MS = 250;

    private final ViewerMemory memory = ViewerMemory.getInstance();

    private final JLabel codecLabel = section();
    private final JLabel threadsLabel = section();
    private final JLabel qualityLabel = section();
    private final JLabel harvestLabel = section();
    private final JLabel compressLabel = section();
    private final JLabel cursorLabel = section();
    private final JLabel sendLabel = section();
    private final JLabel cursorPosLabel = section();
    private final JLabel nativeLabel = section();
    private final JLabel scaledLabel = section();
    private final JLabel tileLabel = section();
    private final JLabel ratioLabel = section();
    private final JLabel tilesLabel = section();

    public SettingsBar() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEtchedBorder(EtchedBorder.LOWERED));
        setPreferredSize(new Dimension(0, 22));

        JPanel sections = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        sections.setOpaque(false);
        sections.add(codecLabel);
        sections.add(threadsLabel);
        sections.add(qualityLabel);
        sections.add(harvestLabel);
        sections.add(compressLabel);
        sections.add(cursorLabel);
        sections.add(sendLabel);
        sections.add(cursorPosLabel);
        sections.add(nativeLabel);
        sections.add(scaledLabel);
        sections.add(tileLabel);
        sections.add(ratioLabel);
        sections.add(tilesLabel);
        add(sections, BorderLayout.WEST);

        Timer timer = new Timer(REFRESH_INTERVAL_MS, e -> refresh());
        timer.start();
    }

    private void refresh() {
        codecLabel.setText("Codec: " + codecName(memory.getCodec().get()));
        threadsLabel.setText("Threads: " + memory.getWorkerThreads().get());
        qualityLabel.setText("Quality: " + memory.getCompressionQuality().get());

        int harvest = memory.getHarvestIntervalMs().get();
        int compress = memory.getCompressionIntervalMs().get();
        int cursor = memory.getCursorIntervalMs().get();
        int send = memory.getSendIntervalMs().get();
        harvestLabel.setText(String.format("Harvest: %dms (%.1ffps)", harvest, fps(harvest)));
        compressLabel.setText(String.format("Compress: %dms (%.1ffps)", compress, fps(compress)));
        cursorLabel.setText(String.format("Cursor: %dms (%.1ffps)", cursor, fps(cursor)));
        sendLabel.setText(String.format("Send: %dms (%.1ffps)", send, fps(send)));

        cursorPosLabel.setText(String.format("Cur: %d,%d",
                memory.getCursorX().get(), memory.getCursorY().get()));

        int nativeW = memory.getNativeWidth().get();
        int nativeH = memory.getNativeHeight().get();
        int scaledW = memory.getDisplayWidth().get();
        int scaledH = memory.getDisplayHeight().get();
        nativeLabel.setText(String.format("Native: %dx%d", nativeW, nativeH));
        scaledLabel.setText(String.format("Scaled: %dx%d", scaledW, scaledH));

        int tile = memory.getTileSize().get();
        tileLabel.setText(String.format("Tile: %dpx", tile));

        double ratio = 0.0;
        int tiles = 0;
        if (scaledW > 0 && scaledH > 0) {
            ratio = ((double) nativeW / scaledW + (double) nativeH / scaledH) / 2.0;
            if (tile > 0) {
                int cols = (scaledW + tile - 1) / tile;
                int rows = (scaledH + tile - 1) / tile;
                tiles = cols * rows;
            }
        }
        ratioLabel.setText(String.format("Ratio: %.2fx", ratio));
        tilesLabel.setText("Tiles: " + tiles);
    }

    /** Frequency implied by a loop interval: 1000 / interval, or 0 when non-positive. */
    private static double fps(int intervalMs) {
        return intervalMs > 0 ? 1000.0 / intervalMs : 0.0;
    }

    /** Human-readable name for a codec mode. */
    static String codecName(Command.Codec codec) {
        return switch (codec) {
            case JPG -> "JPEG";
            case PNG -> "PNG";
            case MIXED_SIZE -> "Mixed (size)";
            case MIXED_TIME -> "Mixed (speed)";
        };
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
