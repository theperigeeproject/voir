package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.Command;
import pl.perigee.voir.protocol.SuperKeyType;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;

/**
 * The viewer's main menu bar: "File" (Connect, Exit), "Operations"
 * (AUTO, STOP, DUMP, sender diagnostics), "View" (incremental paint toggle),
 * and "Settings" (tile size, codec).
 *
 * <p>The "Connect" item only appears when the viewer is backed by a client
 * transport (i.e. it can dial). A server-transport viewer simply waits for the
 * sender to connect.</p>
 */
public final class MainMenuBar extends JMenuBar {

    public MainMenuBar(ViewerConnection connection) {
        add(buildFileMenu(connection));
        add(buildOperationsMenu(connection));
        add(buildViewMenu());
        add(buildSettingsMenu(connection));
    }

    private JMenu buildFileMenu(ViewerConnection connection) {
        JMenu fileMenu = new JMenu("File");

        if (connection instanceof ConnectableViewerConnection connectable) {
            JMenuItem connectItem = new JMenuItem("Connect");
            connectItem.addActionListener(e -> promptAndConnect(connectable));
            fileMenu.add(connectItem);
            fileMenu.addSeparator();
        }

        JMenuItem exitItem = new JMenuItem("Exit");
        exitItem.addActionListener(e -> System.exit(0));
        fileMenu.add(exitItem);

        return fileMenu;
    }

    private JMenu buildOperationsMenu(ViewerConnection connection) {
        JMenu opsMenu = new JMenu("Operations");

        JMenuItem autoItem = new JMenuItem("AUTO");
        autoItem.addActionListener(e -> {
            connection.sendAuto();
            connection.sendDump();
        });
        opsMenu.add(autoItem);

        JMenuItem stopItem = new JMenuItem("STOP");
        stopItem.addActionListener(e -> connection.sendStop());
        opsMenu.add(stopItem);

        JMenuItem dumpItem = new JMenuItem("DUMP");
        dumpItem.addActionListener(e -> connection.sendDump());
        opsMenu.add(dumpItem);

        opsMenu.addSeparator();

        JMenuItem debugItem = new JMenuItem("Request sender diagnostics");
        debugItem.addActionListener(e -> requestDebug(connection));
        opsMenu.add(debugItem);

        return opsMenu;
    }

    /** Sends DEBUG and shows the reply when it lands (the reply is async). */
    private void requestDebug(ViewerConnection connection) {
        ViewerMemory memory = ViewerMemory.getInstance();
        int before = memory.getDebugVersion().get();
        connection.sendDebug();

        javax.swing.Timer poller = new javax.swing.Timer(100, null);
        int[] polls = {0};
        poller.addActionListener(e -> {
            polls[0]++;
            if (memory.getDebugVersion().get() > before) {
                poller.stop();
                showDebugDialog(memory.getDebugText().get());
            } else if (polls[0] > 50) {
                poller.stop();
                JOptionPane.showMessageDialog(this, "No diagnostics reply from the sender.",
                        "Sender diagnostics", JOptionPane.WARNING_MESSAGE);
            }
        });
        poller.setRepeats(true);
        poller.start();
    }

    private void showDebugDialog(String text) {
        javax.swing.JTextArea area = new javax.swing.JTextArea(text == null ? "(empty)" : text, 24, 90);
        area.setEditable(false);
        area.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
        JOptionPane.showMessageDialog(this, new javax.swing.JScrollPane(area),
                "Sender diagnostics", JOptionPane.INFORMATION_MESSAGE);
    }

    private JMenu buildViewMenu() {
        JMenu viewMenu = new JMenu("View");

        JCheckBoxMenuItem incrementalItem = new JCheckBoxMenuItem("Paint tiles as they arrive");
        incrementalItem.setSelected(ViewerMemory.getInstance().getIncrementalPaint().get());
        incrementalItem.addActionListener(e ->
                ViewerMemory.getInstance().getIncrementalPaint().set(incrementalItem.isSelected()));
        viewMenu.add(incrementalItem);

        JCheckBoxMenuItem statsItem = new JCheckBoxMenuItem("Stats");
        statsItem.setSelected(ViewerMemory.getInstance().getShowStats().get());
        statsItem.addActionListener(e ->
                ViewerMemory.getInstance().getShowStats().set(statsItem.isSelected()));
        viewMenu.add(statsItem);

        JCheckBoxMenuItem regionsItem = new JCheckBoxMenuItem("Indicate updated regions");
        regionsItem.setSelected(ViewerMemory.getInstance().getShowUpdateRegions().get());
        regionsItem.addActionListener(e ->
                ViewerMemory.getInstance().getShowUpdateRegions().set(regionsItem.isSelected()));
        viewMenu.add(regionsItem);

        return viewMenu;
    }

    private JMenu buildSettingsMenu(ViewerConnection connection) {
        JMenu settingsMenu = new JMenu("Settings");

        JMenu tileMenu = new JMenu("Tile size");
        ButtonGroup tileGroup = new ButtonGroup();
        for (pl.perigee.voir.protocol.TileSize t : pl.perigee.voir.protocol.TileSize.values()) {
            int size = t.size();
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(size + "x" + size);
            item.setSelected(t == pl.perigee.voir.protocol.TileSize.DEFAULT);
            item.addActionListener(e -> connection.sendSetTileSize(size));
            tileGroup.add(item);
            tileMenu.add(item);
        }
        settingsMenu.add(tileMenu);

        JMenu codecMenu = new JMenu("Codec");
        ButtonGroup codecGroup = new ButtonGroup();
        JRadioButtonMenuItem jpgItem = new JRadioButtonMenuItem("JPEG");
        jpgItem.setSelected(true);
        jpgItem.addActionListener(e -> connection.sendSetCodec(Command.Codec.JPG));
        JRadioButtonMenuItem pngItem = new JRadioButtonMenuItem("PNG");
        pngItem.addActionListener(e -> connection.sendSetCodec(Command.Codec.PNG));
        // The two mixed modes optimise different things: bytes on the wire vs.
        // time to produce the tile.
        JRadioButtonMenuItem mixedSizeItem = new JRadioButtonMenuItem("Mixed (size)");
        mixedSizeItem.addActionListener(e -> connection.sendSetCodec(Command.Codec.MIXED_SIZE));
        JRadioButtonMenuItem mixedTimeItem = new JRadioButtonMenuItem("Mixed (speed)");
        mixedTimeItem.addActionListener(e -> connection.sendSetCodec(Command.Codec.MIXED_TIME));
        codecGroup.add(jpgItem);
        codecGroup.add(pngItem);
        codecGroup.add(mixedSizeItem);
        codecGroup.add(mixedTimeItem);
        codecMenu.add(jpgItem);
        codecMenu.add(pngItem);
        codecMenu.add(mixedSizeItem);
        codecMenu.add(mixedTimeItem);
        settingsMenu.add(codecMenu);

        JMenu superKeyMenu = new JMenu("Super key");
        ButtonGroup superKeyGroup = new ButtonGroup();
        for (SuperKeyType t : SuperKeyType.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(t.name());
            item.setSelected(t == SuperKeyType.AUTO);
            item.addActionListener(e -> connection.sendSetSuperKey(t));
            superKeyGroup.add(item);
            superKeyMenu.add(item);
        }
        settingsMenu.add(superKeyMenu);

        JMenuItem threadsItem = new JMenuItem("Worker threads...");
        threadsItem.addActionListener(e -> promptAndSetThreads(connection));
        settingsMenu.add(threadsItem);

        JMenuItem qualityItem = new JMenuItem("JPEG quality...");
        qualityItem.addActionListener(e -> promptAndSetQuality(connection));
        settingsMenu.add(qualityItem);

        JMenu intervalsMenu = new JMenu("Intervals");
        JMenuItem harvestItem = new JMenuItem("Harvest interval...");
        harvestItem.addActionListener(e -> promptAndSetHarvestInterval(connection));
        JMenuItem compressItem = new JMenuItem("Compression interval...");
        compressItem.addActionListener(e -> promptAndSetCompressInterval(connection));
        JMenuItem cursorItem = new JMenuItem("Cursor interval...");
        cursorItem.addActionListener(e -> promptAndSetCursorInterval(connection));
        JMenuItem sendItem = new JMenuItem("Send interval...");
        sendItem.addActionListener(e -> promptAndSetSendInterval(connection));
        intervalsMenu.add(harvestItem);
        intervalsMenu.add(compressItem);
        intervalsMenu.add(cursorItem);
        intervalsMenu.add(sendItem);
        settingsMenu.add(intervalsMenu);

        return settingsMenu;
    }

    private void promptAndSetThreads(ViewerConnection connection) {
        String input = (String) JOptionPane.showInputDialog(
                this,
                "Worker threads (1-256):",
                "Worker threads",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                String.valueOf(Runtime.getRuntime().availableProcessors()));
        if (input == null) {
            return; // canceled
        }
        int n;
        try {
            n = Integer.parseInt(input.trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Invalid number.", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        connection.sendSetThreads(n);
    }

    private void promptAndSetQuality(ViewerConnection connection) {
        Integer v = promptForInt("JPEG quality (1-100):", "JPEG quality", "70");
        if (v != null) {
            connection.sendSetQuality(v);
        }
    }

    private void promptAndSetHarvestInterval(ViewerConnection connection) {
        Integer v = promptForInt("Harvest interval (ms, 1-10000):", "Harvest interval",
                String.valueOf(ViewerMemory.getInstance().getHarvestIntervalMs().get()));
        if (v != null) {
            connection.sendSetHarvestInterval(v);
        }
    }

    private void promptAndSetCompressInterval(ViewerConnection connection) {
        Integer v = promptForInt("Compression interval (ms, 1-10000):", "Compression interval",
                String.valueOf(ViewerMemory.getInstance().getCompressionIntervalMs().get()));
        if (v != null) {
            connection.sendSetCompressInterval(v);
        }
    }

    private void promptAndSetCursorInterval(ViewerConnection connection) {
        Integer v = promptForInt("Cursor interval (ms, 1-10000):", "Cursor interval",
                String.valueOf(ViewerMemory.getInstance().getCursorIntervalMs().get()));
        if (v != null) {
            connection.sendSetCursorInterval(v);
        }
    }

    private void promptAndSetSendInterval(ViewerConnection connection) {
        Integer v = promptForInt("Send interval (ms, 1-10000):", "Send interval",
                String.valueOf(ViewerMemory.getInstance().getSendIntervalMs().get()));
        if (v != null) {
            connection.sendSetSendInterval(v);
        }
    }

    /** Prompts for an integer, returning null on cancel or invalid input. */
    private Integer promptForInt(String message, String title, String initial) {
        String input = (String) JOptionPane.showInputDialog(
                this, message, title, JOptionPane.QUESTION_MESSAGE, null, null, initial);
        if (input == null) {
            return null; // canceled
        }
        try {
            return Integer.parseInt(input.trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Invalid number.", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }

    private void promptAndConnect(ConnectableViewerConnection connection) {
        String host = (String) JOptionPane.showInputDialog(
                this,
                "Host:",
                "Connect",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                connection.getHost());
        if (host == null) {
            return; // canceled
        }
        host = host.trim();
        if (host.isEmpty()) {
            return;
        }

        String portStr = (String) JOptionPane.showInputDialog(
                this,
                "Port:",
                "Connect",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                String.valueOf(connection.getPort()));
        if (portStr == null) {
            return; // canceled
        }

        int port;
        try {
            port = Integer.parseInt(portStr.trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Invalid port number.", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        connection.connect(host, port);
    }
}
