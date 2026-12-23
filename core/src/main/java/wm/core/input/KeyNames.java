package wm.core.input;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

import wm.core.loc.Loc;

/**
 * Keys by their spoken name. Codes are the game's libGDX ones, which name the
 * place of a key on a US keyboard; what the player's own layout prints there
 * comes from {@link #setLayout}. Keys with a word for a name have it in the
 * "ui" table ("key.comma").
 */
public final class KeyNames {
    private static final Map<Integer, String> WORDS = new HashMap<Integer, String>();
    private static final Map<Character, String> SIGNS = new HashMap<Character, String>();
    private static IntFunction<String> layout;

    static {
        word(19, "up");
        word(20, "down");
        word(21, "left");
        word(22, "right");
        word(66, "enter");
        word(67, "backspace");
        word(61, "tab");
        word(3, "home");
        word(123, "end");
        word(111, "escape");
        word(62, "space");
        word(92, "pageup");
        word(93, "pagedown");
        word(124, "insert");
        word(112, "delete");
        word(120, "printscreen");
        word(121, "pause");
        word(82, "menu");
        word(154, "numpad.divide");
        word(155, "numpad.multiply");
        word(156, "numpad.subtract");
        word(157, "numpad.add");
        word(158, "numpad.dot");
        word(160, "numpad.enter");
        word(161, "numpad.equals");
        sign(55, ',', "comma");
        sign(56, '.', "period");
        sign(74, ';', "semicolon");
        sign(75, '\'', "apostrophe");
        sign(76, '/', "slash");
        sign(73, '\\', "backslash");
        sign(71, '[', "leftbracket");
        sign(72, ']', "rightbracket");
        sign(68, '`', "grave");
        sign(69, '-', "minus");
        sign(70, '=', "equals");
    }

    private KeyNames() {
    }

    private static void word(int code, String name) {
        WORDS.put(code, "key." + name);
    }

    private static void sign(int code, char printed, String name) {
        word(code, name);
        SIGNS.put(printed, "key." + name);
    }

    /** What the player's keyboard prints on a key, "q" or ";"; null = not known. */
    public static void setLayout(IntFunction<String> printed) {
        layout = printed;
    }

    public static boolean isLetter(int code) {
        return code >= 29 && code <= 54;
    }

    public static String say(int code) {
        if (isLetter(code) || SIGNS.containsValue(WORDS.get(code))) {
            String printed = layout == null ? null : layout.apply(code);
            // A keyboard of another alphabet goes by the letters of the US one, as its shortcuts do.
            if (printed != null && printed.length() == 1 && printed.charAt(0) < 0x250) {
                char c = printed.charAt(0);
                return SIGNS.containsKey(c) ? Loc.get("ui", SIGNS.get(c)) : printed.toUpperCase(java.util.Locale.ROOT);
            }
        }
        if (isLetter(code)) {
            return String.valueOf((char) ('A' + code - 29));
        }
        if (WORDS.containsKey(code)) {
            return Loc.get("ui", WORDS.get(code));
        }
        if (code >= 7 && code <= 16) {
            return String.valueOf(code - 7);
        }
        if (code >= 144 && code <= 153) {
            return Loc.get("ui", "key.numpad.digit", "n", code - 144);
        }
        if (code >= 131 && code <= 142) {
            return "F" + (code - 130);
        }
        if (code >= 183 && code <= 194) {
            return "F" + (code - 170);
        }
        return Loc.get("ui", "key.other", "n", code);
    }
}
