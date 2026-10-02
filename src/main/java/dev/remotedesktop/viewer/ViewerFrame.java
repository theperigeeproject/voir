package dev.remotedesktop.viewer;

import java.awt.BorderLayout;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The viewer's main window, wiring together the screen panel, input handler,
 * menu bar, and status bar.
 */
public final class ViewerFrame extends JFrame {

    private final ConnectableViewerConnection connection;

    public ViewerFrame(ConnectableViewerConnection connection) {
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
