package pl.perigee.voir;

import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.sender.SenderMemory;
import java.time.Instant;

/**
 * Renders the sender's live state as text, for the {@code DEBUG} command.
 *
 * <p>Two sections: the settings the sender is actually running with, and one
 * line per registered {@link LoopRunner}. The point is to answer "why is this
 * sender not sending?" without a restart and without a debugger — a loop that
 * stopped ticking, a growing error count, or {@code transmitting=true} with a
 * stale frame are all visible here.</p>
 */
public final class Diagnostics {

    private Diagnostics() {
    }

    /** Builds the report. Never throws: a diagnostic path that can blow up is useless. */
    public static String build() {
        SenderMemory m = SenderMemory.getInstance();
        StringBuilder sb = new StringBuilder(1024);

        sb.append("VOIR SENDER DEBUG ").append(Instant.now()).append('\n');

        sb.append("-- settings\n");
        sb.append("codec=").append(codecName(m.getCodecType().get()))
                .append(" tile=").append(m.getTileSize().get())
                .append(" quality=").append(m.getCompressionQuality().get())
                .append(" threads=").append(m.getWorkerThreads().get())
                .append(" scale=").append(m.getCompressionScaleDown().get()).append("%\n");
        sb.append("intervals harvest=").append(m.getHarvestIntervalMs().get())
                .append("ms compress=").append(m.getCompressionIntervalMs().get())
                .append("ms cursor=").append(m.getCursorIntervalMs().get())
                .append("ms send=").append(m.getSendIntervalMs().get()).append("ms\n");
        sb.append("superkey=").append(m.getSuperKeyType().get())
                .append(" autoSend=").append(m.getAutoSend().get())
                .append(" clientConnected=").append(m.getClientConnected().get())
                .append(" skipHarvesting=").append(m.getSkipHarvesting().get()).append('\n');

        sb.append("-- pipeline\n");
        sb.append("generation=").append(m.getGeneration().get())
                .append(" transmitting=").append(m.getTransmitting().get())
                .append(" hasFrame=").append(m.getFrame().get() != null)
                .append(" hasTransmitter=").append(m.getTransmitter().get() != null).append('\n');
        sb.append("screen=").append(m.getScreenX().get()).append('x').append(m.getScreenY().get())
                .append(" output=").append(m.getOutputWidth().get()).append('x').append(m.getOutputHeight().get())
                .append(" cursor=").append(m.getMouseX().get()).append(':').append(m.getMouseY().get()).append('\n');

        sb.append("-- peer\n");
        sb.append("peerTimeout=").append(m.getPeerTimeoutMs().get()).append("ms");
        long last = m.getLastPeerBytesMs().get();
        if (last == 0) {
            sb.append(" lastPeerBytes=never\n");
        } else {
            sb.append(" lastPeerBytes=").append(System.currentTimeMillis() - last).append("ms ago\n");
        }

        sb.append("-- loops\n");
        for (LoopRunner.Health h : LoopRunner.healthSnapshot()) {
            sb.append(h.name())
                    .append(" alive=").append(h.alive())
                    .append(" iterations=").append(h.iterations())
                    .append(" lastTick=").append(h.lastTickMs()).append("ms")
                    .append(" errors=").append(h.errors());
            if (h.lastError() != null) {
                sb.append(" lastError=").append(h.lastError());
            }
            sb.append('\n');
        }

        // The debug report travels as one protocol frame; a flag-like token in
        // the text would let FrameBuffer's resync logic eat part of it.
        String report = sb.toString();
        if (report.contains("CAFEBABE") || report.contains("DEADBEEF")) {
            report = report.replace("CAFEBABE", "CAFE-BABE").replace("DEADBEEF", "DEAD-BEEF");
        }
        return report;
    }

    private static String codecName(int codecType) {
        return switch (codecType) {
            case Protocol.TYPE_PNG -> Protocol.PNG;
            case Protocol.TYPE_MIXED_SIZE -> Protocol.MIXED_SIZE;
            case Protocol.TYPE_MIXED_TIME -> Protocol.MIXED_TIME;
            default -> Protocol.JPG;
        };
    }
}
