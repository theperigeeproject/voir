package pl.perigee.voir.viewer;

import java.awt.BorderLayout;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The viewer's main window, wiring together the screen panel, input handler,
 * menu bar, and status bar.
 */
public final class ViewerFrame extends JFrame {

    private final ViewerConnection connection;

    public ViewerFrame(ViewerConnection connection) {
        this(connection, false);
    }

    public ViewerFrame(ViewerConnection connection, boolean readOnly) {
        super("Voir");
        this.connection = connection;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        ScreenPanel panel = new ScreenPanel();
        new InputHandler(panel, connection, readOnly);

        JPanel content = new JPanel(new BorderLayout());
        content.add(panel, BorderLayout.CENTER);

        JPanel bars = new JPanel(new BorderLayout());
        bars.add(new SettingsBar(), BorderLayout.NORTH);
        bars.add(new StatusBar(), BorderLayout.SOUTH);
        content.add(bars, BorderLayout.SOUTH);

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
