package dev.remotedesktop.sender;

/**
 * Abstraction over low-level input execution (mouse + keyboard), so the
 * sender's input handling can be exercised without a real display (e.g. in
 * headless tests).
 */
public interface InputExecutor {

    void mouseMove(int x, int y);

    void mousePress(int mask);

    void mouseRelease(int mask);

    void mouseWheel(int amount);

    void keyPress(int vk);

    void keyRelease(int vk);
}
