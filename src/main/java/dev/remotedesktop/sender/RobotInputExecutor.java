package dev.remotedesktop.sender;

import java.awt.AWTException;
import java.awt.Robot;

/**
 * {@link InputExecutor} backed by {@link java.awt.Robot} — the real low-level
 * input implementation used in production.
 */
public final class RobotInputExecutor implements InputExecutor {

    private final Robot robot;

    public RobotInputExecutor() {
        try {
            this.robot = new Robot();
        } catch (AWTException e) {
            throw new IllegalStateException("Failed to initialize Robot", e);
        }
    }

    @Override
    public void mouseMove(int x, int y) {
        robot.mouseMove(x, y);
    }

    @Override
    public void mousePress(int mask) {
        robot.mousePress(mask);
    }

    @Override
    public void mouseRelease(int mask) {
        robot.mouseRelease(mask);
    }

    @Override
    public void mouseWheel(int amount) {
        robot.mouseWheel(amount);
    }

    @Override
    public void keyPress(int vk) {
        robot.keyPress(vk);
    }

    @Override
    public void keyRelease(int vk) {
        robot.keyRelease(vk);
    }
}
