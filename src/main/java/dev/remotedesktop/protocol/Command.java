package dev.remotedesktop.protocol;

/**
 * Client-to-server commands.
 */
public interface Command {

    /** Request a single pack of information: {@code DUMP}. */
    record Dump() implements Command {}

    /** Start automatic streaming: {@code AUTO}. */
    record Auto() implements Command {}

    /** Stop automatic streaming: {@code STOP}. */
    record Stop() implements Command {}

    /** No-op / heartbeat: {@code NOOP}. */
    record Noop() implements Command {}

    /** Move the mouse: {@code MOVE{X}:{Y}}. */
    record Move(int x, int y) implements Command {}

    /** Mouse button press/release: {@code LEFT}/{@code RGHT}:{@code DOWN}/{@code UP}. */
    record MouseButton(Button button, boolean down) implements Command {}

    /** Keyboard event: {@code VKEY}:{@code DOWN}/{@code UP}/{@code PRSS}:{VK}. */
    record Key(KeyAction action, int vk) implements Command {}

    enum Button { LEFT, RIGHT }

    enum KeyAction { DOWN, UP, PRESS }
}
