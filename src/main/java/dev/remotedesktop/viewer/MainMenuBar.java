package dev.remotedesktop.viewer;

import dev.remotedesktop.protocol.Command;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;

/**
 * The viewer's main menu bar: "File" (Connect, Exit), "Operations"
 * (AUTO, STOP, DUMP), "View" (incremental paint toggle), and "Settings"
 * (tile size, codec).
 */
public final class MainMenuBar extends JMenuBar {

    public MainMenuBar(ConnectableViewerConnection connection) {
        add(buildFileMenu(connection));
        add(buildOperationsMenu(connection));
        add(buildViewMenu());
        add(buildSettingsMenu(connection));
    }

    private JMenu buildFileMenu(ConnectableViewerConnection connection) {
        JMenu fileMenu = new JMenu("File");

        JMenuItem connectItem = new JMenuItem("Connect");
        connectItem.addActionListener(e -> promptAndConnect(connection));
        fileMenu.add(connectItem);

        fileMenu.addSeparator();

        JMenuItem exitItem = new JMenuItem("Exit");
        exitItem.addActionListener(e -> System.exit(0));
        fileMenu.add(exitItem);

        return fileMenu;
    }

    private JMenu buildOperationsMenu(ConnectableViewerConnection connection) {
        JMenu opsMenu = new JMenu("Operations");

        JMenuItem autoItem = new JMenuItem("AUTO");
        autoItem.addActionListener(e -> connection.sendAuto());
        opsMenu.add(autoItem);

        JMenuItem stopItem = new JMenuItem("STOP");
        stopItem.addActionListener(e -> connection.sendStop());
        opsMenu.add(stopItem);

        JMenuItem dumpItem = new JMenuItem("DUMP");
        dumpItem.addActionListener(e -> connection.sendDump());
        opsMenu.add(dumpItem);

        return opsMenu;
    }

    private JMenu buildViewMenu() {
        JMenu viewMenu = new JMenu("View");

        JCheckBoxMenuItem incrementalItem = new JCheckBoxMenuItem("Paint tiles as they arrive");
        incrementalItem.setSelected(ViewerMemory.getInstance().getIncrementalPaint().get());
        incrementalItem.addActionListener(e ->
                ViewerMemory.getInstance().getIncrementalPaint().set(incrementalItem.isSelected()));
        viewMenu.add(incrementalItem);

        return viewMenu;
    }

    private JMenu buildSettingsMenu(ConnectableViewerConnection connection) {
        JMenu settingsMenu = new JMenu("Settings");

        JMenu tileMenu = new JMenu("Tile size");
        ButtonGroup tileGroup = new ButtonGroup();
        int[] tileSizes = {16, 64, 256};
        for (int size : tileSizes) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(size + "x" + size);
            item.setSelected(size == 256);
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
        JRadioButtonMenuItem mixedItem = new JRadioButtonMenuItem("Mixed");
        mixedItem.addActionListener(e -> connection.sendSetCodec(Command.Codec.MIXED));
        codecGroup.add(jpgItem);
        codecGroup.add(pngItem);
        codecGroup.add(mixedItem);
        codecMenu.add(jpgItem);
        codecMenu.add(pngItem);
        codecMenu.add(mixedItem);
        settingsMenu.add(codecMenu);

        return settingsMenu;
    }

    private void promptAndConnect(ConnectableViewerConnection connection) {
        String host = (String) JOptionPane.showInputDialog(
                this,
                "Host:",
                "Connect",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                dev.remotedesktop.transport.ClientTransport.DEFAULT_HOST);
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
                String.valueOf(dev.remotedesktop.transport.ClientTransport.DEFAULT_PORT));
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
