package wm.module;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;

import wm.contracts.WmLog;

/**
 * Game-touching dev-driver verbs, module-side: the host routes /input and
 * /screenshot here via devCommand because the shipped shim loads the game
 * outside the system loader — only module code (parented on the game's
 * loader) can link against it. Render-thread-only; the dev server marshals.
 */
final class DevDriver {
    private DevDriver() {
    }

    private static final Map<String, Integer> VERBS = new HashMap<String, Integer>();

    static {
        VERBS.put("up", 19);
        VERBS.put("down", 20);
        VERBS.put("left", 21);
        VERBS.put("right", 22);
        VERBS.put("enter", 66);
        VERBS.put("escape", 111);
        VERBS.put("space", 62);
        VERBS.put("tab", 61);
        VERBS.put("backspace", 67);
        VERBS.put("home", 3);
        VERBS.put("end", 123);
        VERBS.put("z", 54);
        VERBS.put("r", 46);
        VERBS.put("i", 37);
        for (int f = 1; f <= 12; f++) {
            VERBS.put("f" + f, 130 + f);
        }
        for (char c = 'a'; c <= 'z'; c++) {
            VERBS.put(String.valueOf(c), 29 + c - 'a');
        }
        VERBS.put("0", 7);
        VERBS.put("pageup", 92);
        VERBS.put("pagedown", 93);
        VERBS.put("semicolon", 74);
        VERBS.put("comma", 55);
        VERBS.put("period", 56);
        VERBS.put("leftbracket", 71);
        VERBS.put("backslash", 73);
        VERBS.put("slash", 76);
        VERBS.put("rightbracket", 72);
        for (int d = 1; d <= 9; d++) {
            VERBS.put(String.valueOf(d), 7 + d); // Input.Keys.NUM_1..NUM_9 = 8..16
        }
    }

    /**
     * Drives the FULL input chain — our navigator's processor at the
     * multiplexer head, then the game's stage — exactly what a physical
     * keypress reaches. "type:<text>" feeds keyTyped (the type-ahead path).
     */
    static String input(String verb, WmInput input) {
        verb = verb.trim();
        InputProcessor proc = Gdx.input.getInputProcessor();
        if (proc == null) {
            return "no input processor yet";
        }
        // "ctrl+", "shift+", "alt+" prefixes (any order): the processor path reads
        // live key state and can't fake held modifiers, so a modified verb
        // goes to the mod's own key path with the modifiers given. A chord
        // the mod leaves unconsumed stops there — the game reads its
        // modifiers from the live keyboard too.
        boolean shift = false;
        boolean ctrl = false;
        boolean alt = false;
        String rest = verb.toLowerCase();
        while (rest.startsWith("shift+") || rest.startsWith("ctrl+") || rest.startsWith("alt+")) {
            if (rest.startsWith("shift+")) {
                shift = true;
                rest = rest.substring(6);
            } else if (rest.startsWith("ctrl+")) {
                ctrl = true;
                rest = rest.substring(5);
            } else {
                alt = true;
                rest = rest.substring(4);
            }
        }
        if (shift || ctrl || alt) {
            Integer chordCode = VERBS.get(rest);
            if (chordCode == null) {
                return "unknown key '" + rest + "' in " + verb;
            }
            return "ok: " + verb + " -> keycode " + chordCode + " consumed=" + input.key(chordCode, shift, ctrl, alt)
                    + " (mod key path only)";
        }
        // An action of the key table by its id ("glance.vitals", "nav.UP").
        Boolean acted = input.act(verb);
        if (acted != null) {
            return "ok: action " + verb + " consumed=" + acted;
        }
        if (verb.startsWith("type:")) {
            String text = verb.substring(5);
            for (int i = 0; i < text.length(); i++) {
                // Each character has a key press of its own: the game's fields read its code off the typed event.
                char c = Character.toLowerCase(text.charAt(i));
                int key = c >= 'a' && c <= 'z' ? 29 + c - 'a' : c >= '0' && c <= '9' ? 7 + c - '0' : c == ' ' ? 62 : 0;
                proc.keyDown(key);
                proc.keyTyped(text.charAt(i));
                proc.keyUp(key);
            }
            return "typed: " + text;
        }
        Integer code;
        if (verb.startsWith("key:")) {
            try {
                code = Integer.parseInt(verb.substring(4).trim());
            } catch (NumberFormatException e) {
                return "bad keycode: " + verb;
            }
        } else {
            code = VERBS.get(verb.toLowerCase());
        }
        if (code == null) {
            return "unknown verb '" + verb + "' (use " + VERBS.keySet() + ", type:<text>, or key:<code>)";
        }
        boolean consumed = proc.keyDown(code);
        proc.keyUp(code);
        return "ok: " + verb + " -> keycode " + code + " consumed=" + consumed;
    }

    static String screenshot(String path) {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Pixmap pixmap = ScreenUtils.getFrameBufferPixmap(0, 0, w, h);
        try {
            PixmapIO.writePNG(Gdx.files.absolute(path), pixmap, -1, true);
        } finally {
            pixmap.dispose();
        }
        return path;
    }

    /**
     * The game defaults to non-continuous rendering (frames only on input /
     * requestRendering), which would starve dev-server jobs and long-poll
     * clients. While the dev server is up, keep the loop rendering; the game
     * re-applies its own option during load, so re-assert every frame.
     */
    static void ensureContinuousRendering() {
        try {
            if (Gdx.graphics != null && !Gdx.graphics.isContinuousRendering()) {
                Gdx.graphics.setContinuousRendering(true);
                WmLog.info("dev: forced continuous rendering");
            }
        } catch (Throwable t) {
            WmLog.error("ensureContinuousRendering failed", t);
        }
    }

    static String popups() {
        StringBuilder sb = new StringBuilder();
        for (com.worldwalkergames.ui.popup.IPopUp p : Game.popups()) {
            sb.append(sb.length() > 0 ? ", " : "").append(p.getClass().getSimpleName());
        }
        return sb.length() == 0 ? "none" : sb.toString();
    }

    /** The raw actor tree of the top popup, else of the screen's stages: class, text, flags, bounds. */
    static String actors() {
        StringBuilder sb = new StringBuilder();
        java.util.List<com.worldwalkergames.ui.popup.IPopUp> popups = Game.popups();
        if (!popups.isEmpty()) {
            dump(popups.get(popups.size() - 1).getDisplay(), 0, sb);
        } else {
            for (com.badlogic.gdx.scenes.scene2d.Stage stage : Game.stages()) {
                dump(stage.getRoot(), 0, sb);
            }
        }
        return sb.toString();
    }

    private static void dump(com.badlogic.gdx.scenes.scene2d.Actor a, int depth, StringBuilder sb) {
        if (a == null) {
            return;
        }
        for (int i = 0; i < depth; i++) {
            sb.append(' ');
        }
        String text = wm.module.screens.Actors.ownText(a);
        sb.append(a.getClass().getName().replaceAll("^.*\\.", ""));
        if (a.getName() != null) {
            sb.append(" name=").append(a.getName());
        }
        if (!wm.module.screens.Actors.shown(a)) {
            sb.append(" HIDDEN");
        }
        if (wm.module.screens.Actors.clickable(a)) {
            sb.append(" click");
        }
        if (wm.module.screens.Actors.hasTooltip(a)) {
            sb.append(" tip");
        }
        sb.append(" @").append((int) a.getX()).append(',').append((int) a.getY()).append(' ')
                .append((int) a.getWidth()).append('x').append((int) a.getHeight());
        if (text != null) {
            sb.append(" \"").append(text.replace('\n', '|')).append('"');
        }
        sb.append('\n');
        if (a instanceof com.badlogic.gdx.scenes.scene2d.Group && a.isVisible()) {
            for (com.badlogic.gdx.scenes.scene2d.Actor child : ((com.badlogic.gdx.scenes.scene2d.Group) a)
                    .getChildren().toArray()) {
                dump(child, depth + 1, sb);
            }
        }
    }
}
