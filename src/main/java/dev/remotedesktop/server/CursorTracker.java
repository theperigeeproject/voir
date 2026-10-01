package dev.remotedesktop.server;

import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;

/**
 * Tracks the current mouse cursor position into {@link Memory}.
 */
public final class CursorTracker extends ServerLoopRunner {

    public CursorTracker() {
        super(50);
    }

    @Override
    protected void tick() {
        PointerInfo info = MouseInfo.getPointerInfo();
        if (info == null) {
            return;
        }
        Point p = info.getLocation();
        memory.getMouseX().set(p.x);
        memory.getMouseY().set(p.y);
    }
}
