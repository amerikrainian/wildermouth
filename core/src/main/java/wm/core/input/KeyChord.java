package wm.core.input;

import wm.core.loc.Loc;

/**
 * A key with the modifiers it requires. Keycodes are the engine's (the module
 * registers them); the spoken name is a Loc key, so the key help says the
 * chord the table actually binds. A {@link #digits()} chord is a family: any
 * digit key matches, and the digit's index (0 for "1") reaches the handler.
 */
public final class KeyChord {
    private static final int DIGITS = Integer.MIN_VALUE;

    public final int keycode;
    public final boolean shift;
    public final boolean ctrl;
    public final boolean alt;

    private KeyChord(int keycode, boolean shift, boolean ctrl, boolean alt) {
        this.keycode = keycode;
        this.shift = shift;
        this.ctrl = ctrl;
        this.alt = alt;
    }

    public static KeyChord of(int keycode) {
        return new KeyChord(keycode, false, false, false);
    }

    /** One as pressed, with the modifiers held. */
    public static KeyChord of(int keycode, boolean shift, boolean ctrl, boolean alt) {
        return new KeyChord(keycode, shift, ctrl, alt);
    }

    public static KeyChord digits() {
        return new KeyChord(DIGITS, false, false, false);
    }

    public KeyChord shift() {
        return new KeyChord(keycode, true, ctrl, alt);
    }

    public KeyChord ctrl() {
        return new KeyChord(keycode, shift, true, alt);
    }

    public KeyChord alt() {
        return new KeyChord(keycode, shift, ctrl, true);
    }

    public boolean isDigits() {
        return keycode == DIGITS;
    }

    /**
     * The more modifiers a chord requires, the more specific; at the same
     * modifiers a named key beats the digits family (Ctrl+1 bound by itself
     * wins over a Ctrl+digits chord).
     */
    int specificity() {
        return 2 * ((shift ? 1 : 0) + (ctrl ? 1 : 0) + (alt ? 1 : 0)) + (isDigits() ? 0 : 1);
    }

    /**
     * Held modifiers the chord does not ask for are ignored (Shift+Up still
     * moves up); the registry prefers the most specific chord that matches.
     */
    boolean matches(int pressedKeycode, int pressedDigit, boolean shiftHeld, boolean ctrlHeld,
            boolean altHeld) {
        if (shift && !shiftHeld || ctrl && !ctrlHeld || alt && !altHeld) {
            return false;
        }
        return isDigits() ? pressedDigit >= 0 : keycode == pressedKeycode;
    }

    /** Whether exactly the modifiers it asks for are held. */
    boolean exactly(boolean shiftHeld, boolean ctrlHeld, boolean altHeld) {
        return shift == shiftHeld && ctrl == ctrlHeld && alt == altHeld;
    }

    /** Whether a press of the other is answered by this one too, unless something asks for its modifiers. */
    public boolean covers(KeyChord other) {
        return matches(other.keycode, -1, other.shift, other.ctrl, other.alt);
    }

    /** "ctrl+shift+72": as it is saved. */
    String save() {
        return (ctrl ? "ctrl+" : "") + (alt ? "alt+" : "") + (shift ? "shift+" : "") + keycode;
    }

    /** One as saved, or null for what is none. */
    static KeyChord parse(String saved) {
        boolean shift = false;
        boolean ctrl = false;
        boolean alt = false;
        String[] parts = saved.split("\\+");
        for (int i = 0; i < parts.length - 1; i++) {
            shift |= parts[i].equals("shift");
            ctrl |= parts[i].equals("ctrl");
            alt |= parts[i].equals("alt");
        }
        try {
            int code = Integer.parseInt(parts[parts.length - 1]);
            return code > 0 ? new KeyChord(code, shift, ctrl, alt) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KeyChord && sameChord((KeyChord) o);
    }

    @Override
    public int hashCode() {
        return save().hashCode();
    }

    boolean sameChord(KeyChord other) {
        return keycode == other.keycode && shift == other.shift && ctrl == other.ctrl && alt == other.alt;
    }

    /** "1 to n", capped at the nine digit keys; "1" for a single one. */
    public static String digitsName(int n) {
        n = Math.min(n, 9);
        return n == 1 ? "1" : Loc.get("ui", "key.digits", "n", n);
    }

    /** The chord as spoken: "Ctrl+Shift+1 to 5", "Shift+Tab". */
    public String display(int digitCount) {
        String name = isDigits() ? digitsName(digitCount) : KeyNames.say(keycode);
        if (shift) {
            name = Loc.get("ui", "key.shift", "key", name);
        }
        if (alt) {
            name = Loc.get("ui", "key.alt", "key", name);
        }
        if (ctrl) {
            name = Loc.get("ui", "key.ctrl", "key", name);
        }
        return name;
    }
}
