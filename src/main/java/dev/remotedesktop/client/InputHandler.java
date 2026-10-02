package dev.remotedesktop.client;

import dev.remotedesktop.ActionCoalescer;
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
 * the resulting events to a {@link ClientConnection}.
 */
public final class InputHandler {

    private final ScreenPanel panel;
    private final ClientConnection connection;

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

    public InputHandler(ScreenPanel panel, ClientConnection connection) {
        this.panel = panel;
        this.connection = connection;
        register();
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
}
