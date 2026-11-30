package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Command;
import pl.perigee.voir.protocol.FrameBuffer;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.protocol.SuperKeyType;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Receives viewer-to-sender commands and dispatches parsed {@link Command}s.
 */
public final class Receiver {

    private final FrameBuffer buffer = new FrameBuffer();

    /** Receives each parsed command. Dummy by default. */
    private Consumer<Command> commandDispatcher = c -> {};

    public Receiver() {
        buffer.setFrameDispatcher(this::onFrame);
    }

    public void setCommandDispatcher(Consumer<Command> commandDispatcher) {
        this.commandDispatcher = commandDispatcher;
    }

    /** Appends incoming bytes and dispatches any complete commands. */
    public void accept(byte[] incoming) {
        buffer.accept(incoming);
    }

    private void onFrame(byte[] payload) {
        Command cmd = parse(new String(payload, StandardCharsets.US_ASCII));
        if (cmd != null) {
            commandDispatcher.accept(cmd);
        }
    }

    private static Command parse(String s) {
        if (s.equals(Protocol.DUMP)) {
            return new Command.Dump();
        }
        if (s.equals(Protocol.AUTO)) {
            return new Command.Auto();
        }
        if (s.equals(Protocol.STOP)) {
            return new Command.Stop();
        }
        if (s.equals(Protocol.NOOP)) {
            return new Command.Noop();
        }
        if (s.equals(Protocol.DEBUG)) {
            return new Command.Debug();
        }
        if (s.startsWith(Protocol.MOVE)) {
            return parseMove(s);
        }
        if (s.startsWith(Protocol.LEFT)) {
            return parseMouseButton(s, Command.Button.LEFT);
        }
        if (s.startsWith(Protocol.RGHT)) {
            return parseMouseButton(s, Command.Button.RIGHT);
        }
        if (s.startsWith(Protocol.VKEY)) {
            return parseKey(s);
        }
        if (s.startsWith(Protocol.SCRL)) {
            return parseScroll(s);
        }
        if (s.startsWith(Protocol.SETTILE)) {
            return parseSetTileSize(s);
        }
        if (s.startsWith(Protocol.SETCODEC)) {
            return parseSetCodec(s);
        }
        if (s.startsWith(Protocol.SETTHREADS)) {
            return parseSetThreads(s);
        }
        if (s.startsWith(Protocol.SETQUALITY)) {
            return parseSetQuality(s);
        }
        if (s.startsWith(Protocol.SETHARVEST)) {
            return parseSetHarvest(s);
        }
        if (s.startsWith(Protocol.SETCOMPRESS)) {
            return parseSetCompress(s);
        }
        if (s.startsWith(Protocol.SETCURSOR)) {
            return parseSetCursor(s);
        }
        if (s.startsWith(Protocol.SETSEND)) {
            return parseSetSend(s);
        }
        if (s.startsWith(Protocol.SETSUPERKEY)) {
            return parseSetSuperKey(s);
        }
        return null;
    }

    private static Command.Move parseMove(String s) {
        // "MOVE{X}:{Y}"
        String[] parts = s.substring(Protocol.MOVE.length()).split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            return new Command.Move(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.MouseButton parseMouseButton(String s, Command.Button button) {
        // "{LEFT|RGHT}:{DOWN|UP}"
        String suffix = s.substring(Protocol.LEFT.length());
        if (suffix.equals(":" + Protocol.DOWN)) {
            return new Command.MouseButton(button, true);
        }
        if (suffix.equals(":" + Protocol.UP)) {
            return new Command.MouseButton(button, false);
        }
        return null;
    }

    private static Command.Scroll parseScroll(String s) {
        // "SCRL{amount}"
        try {
            return new Command.Scroll(Integer.parseInt(s.substring(Protocol.SCRL.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetTileSize parseSetTileSize(String s) {
        // "SETTILE{size}"
        try {
            return new Command.SetTileSize(Integer.parseInt(s.substring(Protocol.SETTILE.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetCodec parseSetCodec(String s) {
        // "SETCODEC{JPG|PNG|MIXED_SIZE|MIXED_TIME}"
        String codec = s.substring(Protocol.SETCODEC.length());
        if (codec.equals(Protocol.JPG)) {
            return new Command.SetCodec(Command.Codec.JPG);
        }
        if (codec.equals(Protocol.PNG)) {
            return new Command.SetCodec(Command.Codec.PNG);
        }
        if (codec.equals(Protocol.MIXED_SIZE)) {
            return new Command.SetCodec(Command.Codec.MIXED_SIZE);
        }
        if (codec.equals(Protocol.MIXED_TIME)) {
            return new Command.SetCodec(Command.Codec.MIXED_TIME);
        }
        return null;
    }

    private static Command.SetThreads parseSetThreads(String s) {
        // "SETTHREADS{n}"
        try {
            return new Command.SetThreads(Integer.parseInt(s.substring(Protocol.SETTHREADS.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetQuality parseSetQuality(String s) {
        // "SETQUALITY{n}"
        try {
            return new Command.SetQuality(Integer.parseInt(s.substring(Protocol.SETQUALITY.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetHarvestInterval parseSetHarvest(String s) {
        // "SETHARVEST{ms}"
        try {
            return new Command.SetHarvestInterval(Integer.parseInt(s.substring(Protocol.SETHARVEST.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetCompressInterval parseSetCompress(String s) {
        // "SETCOMPRESS{ms}"
        try {
            return new Command.SetCompressInterval(Integer.parseInt(s.substring(Protocol.SETCOMPRESS.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetCursorInterval parseSetCursor(String s) {
        // "SETCURSOR{ms}"
        try {
            return new Command.SetCursorInterval(Integer.parseInt(s.substring(Protocol.SETCURSOR.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetSendInterval parseSetSend(String s) {
        // "SETSEND{ms}"
        try {
            return new Command.SetSendInterval(Integer.parseInt(s.substring(Protocol.SETSEND.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Command.SetSuperKey parseSetSuperKey(String s) {
        // "SETSUPERKEY{WIN|MAC|AUTO}"
        SuperKeyType type = SuperKeyType.parse(s.substring(Protocol.SETSUPERKEY.length()));
        return type == null ? null : new Command.SetSuperKey(type);
    }

    private static Command.Key parseKey(String s) {
        // "VKEY:{DOWN|UP|PRSS}:{VK}"
        String[] parts = s.substring(Protocol.VKEY.length() + 1).split(":");
        if (parts.length != 2) {
            return null;
        }
        Command.KeyAction action;
        switch (parts[0]) {
            case Protocol.DOWN:
                action = Command.KeyAction.DOWN;
                break;
            case Protocol.UP:
                action = Command.KeyAction.UP;
                break;
            case Protocol.PRSS:
                action = Command.KeyAction.PRESS;
                break;
            default:
                return null;
        }
        try {
            return new Command.Key(action, Integer.parseInt(parts[1]));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
