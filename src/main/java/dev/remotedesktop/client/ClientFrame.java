package dev.remotedesktop.client;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * The client's main window, wiring together the screen panel, input handler,
 * and menu bar.
 */
public final class ClientFrame extends JFrame {

    private final ClientConnection connection;

    public ClientFrame(ClientConnection connection) {
        super("Voir");
        this.connection = connection;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        ScreenPanel panel = new ScreenPanel();
        new InputHandler(panel, connection);

        setJMenuBar(new MainMenuBar(connection));
        setContentPane(panel);

        pack();
        setLocationRelativeTo(null);
    }

    /** Shows the frame on the EDT. */
    public void showFrame() {
        SwingUtilities.invokeLater(() -> setVisible(true));
    }
}
