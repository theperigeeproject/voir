package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.AWTException;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;

/**
 * Captures full-screen frames into {@link SenderMemory}'s double buffers.
 */
public final class ScreenHarvester extends SenderLoopRunner {

    private final Robot robot;
    private final Rectangle screen;

    public ScreenHarvester() {
        super("screen-harvester", Protocol.DEFAULT_HARVEST_INTERVAL_MS);
        try {
            this.robot = new Robot();
        } catch (AWTException e) {
            throw new IllegalStateException("Failed to create Robot for screen capture", e);
        }
        this.screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
    }

    @Override
    protected boolean shouldSkip() {
        // No viewer connected → nothing to stream → don't waste cycles capturing.
        return super.shouldSkip() || !memory.getClientConnected().get();
    }

    @Override
    protected void tick() {
        sleepMs.set(memory.getHarvestIntervalMs().get());
        BufferedImage frame = robot.createScreenCapture(screen);
        memory.setBack(frame);
        memory.swap();
        memory.getHarvestTimestamp().set(System.currentTimeMillis());
        memory.getScreenX().set(screen.width);
        memory.getScreenY().set(screen.height);
    }
}
