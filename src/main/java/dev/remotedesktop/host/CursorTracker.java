package dev.remotedesktop.host;

import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;

/**
 * Tracks the current mouse cursor position into {@link HostMemory}.
 */
public final class CursorTracker extends HostLoopRunner {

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
