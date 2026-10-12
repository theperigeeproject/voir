package dev.remotedesktop.protocol;

import java.util.Locale;

/**
 * The "super" modifier key mapping applied by the sender when executing
 * keyboard input. Both the macOS Cmd key ({@code VK_META}) and the
 * Windows/Super key ({@code VK_WINDOWS}) collapse to a single concrete key on
 * the sender's side, so a viewer on one platform can drive the super key of a
 * sender on another.
 */
public enum SuperKeyType {

    /** Map both incoming super keys to {@code VK_WINDOWS} (524). */
    WIN,

    /** Map both incoming super keys to {@code VK_META} (157). */
    MAC,

    /** Resolve from the current OS at runtime. */
    AUTO;

    /** Case-insensitive parse; returns {@code null} on unknown input. */
    public static SuperKeyType parse(String s) {
        if (s == null) {
            return null;
        }
        return switch (s.trim().toUpperCase(Locale.ROOT)) {
            case "WIN" -> WIN;
            case "MAC" -> MAC;
            case "AUTO" -> AUTO;
            default -> null;
        };
    }

    /** Resolves {@code AUTO} to a concrete type from the OS name (Linux -> WIN). */
    public SuperKeyType resolve() {
        if (this != AUTO) {
            return this;
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("mac") ? MAC : WIN;
    }
}
