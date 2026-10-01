package dev.remotedesktop.client;

import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;

/**
 * The client's main menu bar: "File" (Connect, Exit) and "Operations"
 * (AUTO, STOP, DUMP).
 */
public final class MainMenuBar extends JMenuBar {

    public MainMenuBar(ClientConnection connection) {
        add(buildFileMenu(connection));
        add(buildOperationsMenu(connection));
    }

    private JMenu buildFileMenu(ClientConnection connection) {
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

    private JMenu buildOperationsMenu(ClientConnection connection) {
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

    private void promptAndConnect(ClientConnection connection) {
        String host = (String) JOptionPane.showInputDialog(
                this,
                "Host:",
                "Connect",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                ClientConnection.DEFAULT_HOST);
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
                String.valueOf(ClientConnection.DEFAULT_PORT));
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
