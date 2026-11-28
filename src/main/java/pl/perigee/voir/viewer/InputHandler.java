package pl.perigee.voir.viewer;

import pl.perigee.voir.ActionCoalescer;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;

/**
 * Registers mouse and key listeners on a {@link ScreenPanel} and forwards
 * the resulting events to a {@link ViewerConnection}.
 */
public final class InputHandler {

    private final ScreenPanel panel;
    private final ViewerConnection connection;

    /** Coalesces mouse-move events into a single trailing send. */
    private final ActionCoalescer moveCoalescer = new ActionCoalescer() {
        @Override
        protected void action() {
            Point image = panel.toImageCoords(lastMovePoint);
            connection.sendMove(image.x, image.y);
        }
    };

    /** The most recent mouse position (panel space). */
    private Point lastMovePoint = new Point(0, 0);

    public InputHandler(ScreenPanel panel, ViewerConnection connection) {
        this(panel, connection, false);
    }

    /**
     * When {@code readOnly} is true, no input listeners are registered: the
     * viewer forwards nothing, but streaming control (AUTO/DUMP) and heartbeats
     * (NOOP) still flow through the connection — those are not input.
     */
    public InputHandler(ScreenPanel panel, ViewerConnection connection, boolean readOnly) {
        this.panel = panel;
        this.connection = connection;
        if (!readOnly) {
            register();
            registerTabDispatcher();
        }
    }

    private void register() {
        panel.addMouseListener(new MouseListener() {
            @Override
            public void mousePressed(MouseEvent e) {
                moveTo(e.getPoint());
                if (e.getButton() == MouseEvent.BUTTON1) {
                    connection.sendLeftDown();
                } else if (e.getButton() == MouseEvent.BUTTON3) {
                    connection.sendRightDown();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                moveTo(e.getPoint());
                if (e.getButton() == MouseEvent.BUTTON1) {
                    connection.sendLeftUp();
                } else if (e.getButton() == MouseEvent.BUTTON3) {
                    connection.sendRightUp();
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
            }

            @Override
            public void mouseEntered(MouseEvent e) {
            }

            @Override
            public void mouseExited(MouseEvent e) {
            }
        });

        panel.addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                connection.sendScroll(e.getWheelRotation());
            }
        });

        panel.addMouseMotionListener(new MouseMotionListener() {
            @Override
            public void mouseMoved(MouseEvent e) {
                moveTo(e.getPoint());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                moveTo(e.getPoint());
            }
        });

        panel.addKeyListener(new KeyListener() {
            @Override
            public void keyPressed(KeyEvent e) {
                connection.sendKeyDown(e.getKeyCode());
            }

            @Override
            public void keyReleased(KeyEvent e) {
                connection.sendKeyUp(e.getKeyCode());
            }

            @Override
            public void keyTyped(KeyEvent e) {
            }
        });
    }

    /** Records the latest mouse position and coalesces a move send. */
    private void moveTo(Point p) {
        lastMovePoint = p;
        moveCoalescer.fire();
    }

    /**
     * Intercepts TAB (and Shift/Ctrl+TAB) before Swing's focus traversal can
     * consume it. On macOS the screen menu bar defeats
     * {@code setFocusTraversalKeysEnabled(false)}, so TAB never reaches the
     * panel's {@link KeyListener}; a {@code KeyEventDispatcher} runs ahead of
     * focus traversal and forwards TAB directly. Only intercepts while the
     * panel has focus, so the viewer's own dialogs still tab normally.
     */
    private void registerTabDispatcher() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            if (e.getKeyCode() != KeyEvent.VK_TAB) {
                return false;
            }
            if (!panel.hasFocus()) {
                return false;
            }
            if (e.getID() == KeyEvent.KEY_PRESSED) {
                connection.sendKeyDown(KeyEvent.VK_TAB);
                return true;
            }
            if (e.getID() == KeyEvent.KEY_RELEASED) {
                connection.sendKeyUp(KeyEvent.VK_TAB);
                return true;
            }
            return false;
        });
    }
}
