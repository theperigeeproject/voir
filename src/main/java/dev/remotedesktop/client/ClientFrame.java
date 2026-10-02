package dev.remotedesktop.client;

import java.awt.BorderLayout;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The client's main window, wiring together the screen panel, input handler,
 * menu bar, and status bar.
 */
public final class ClientFrame extends JFrame {

    private final ClientConnection connection;

    public ClientFrame(ClientConnection connection) {
        super("Voir");
        this.connection = connection;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        ScreenPanel panel = new ScreenPanel();
        new InputHandler(panel, connection);

        JPanel content = new JPanel(new BorderLayout());
        content.add(panel, BorderLayout.CENTER);
        content.add(new StatusBar(), BorderLayout.SOUTH);

        setJMenuBar(new MainMenuBar(connection));
        setContentPane(content);

        pack();
        setLocationRelativeTo(null);
    }

    /** Shows the frame on the EDT. */
    public void showFrame() {
        SwingUtilities.invokeLater(() -> setVisible(true));
    }
}
