package wm.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.model.player.PlayerModel;
import com.worldwalkergames.legacy.options.Keymap;
import com.worldwalkergames.legacy.ui.menu.OptionsDialog;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.core.input.KeyChord;
import wm.core.settings.StringSetting;

/**
 * Keys given to the game's own actions whose keys the mod takes. They stand
 * beside the game's, which work again without the mod. Each player has them
 * put in once, so that one taken out stays out; which have is kept in the
 * settings as {@code id=1,id=1}, the number being the last of the additions
 * they had.
 */
public final class GameKeyScheme {
    private static final int LATEST = 3;

    private static final class Extra {
        final int since; // the additions it came with
        final Keymap.Actions action;
        final KeyChord chord;

        Extra(int since, Keymap.Actions action, KeyChord chord) {
            this.since = since;
            this.action = action;
            this.chord = chord;
        }
    }

    private static final List<Extra> EXTRAS = new ArrayList<Extra>();

    static {
        EXTRAS.add(new Extra(1, Keymap.Actions.mission_selectHero1, KeyChord.of(131).shift())); // F1
        EXTRAS.add(new Extra(1, Keymap.Actions.mission_selectNextHero, KeyChord.of(42))); // N
        EXTRAS.add(new Extra(1, Keymap.Actions.mission_selectPreviousHero, KeyChord.of(42).shift()));
        EXTRAS.add(new Extra(1, Keymap.Actions.global_openEntityBrowser, KeyChord.of(31).ctrl())); // C
        EXTRAS.add(new Extra(1, Keymap.Actions.mission_selectOtherAbility_1, KeyChord.of(45).ctrl())); // Q
        EXTRAS.add(new Extra(1, Keymap.Actions.mission_selectOtherAbility_2, KeyChord.of(33).ctrl())); // E
        EXTRAS.add(new Extra(1, Keymap.Actions.campaign_notificationAction, KeyChord.of(66).ctrl())); // Enter
    }

    static {
        // H is the mod's in a mission; the hero's ways to end the turn go by number, as their attacks do.
        Keymap.Actions[] ends = {Keymap.Actions.mission_endTurn_1, Keymap.Actions.mission_endTurn_2,
                Keymap.Actions.mission_endTurn_3, Keymap.Actions.mission_endTurn_4, Keymap.Actions.mission_endTurn_5,
                Keymap.Actions.mission_endTurn_6};
        for (int i = 0; i < ends.length; i++) {
            EXTRAS.add(new Extra(3, ends[i], KeyChord.of(8 + i).ctrl())); // 1 to 6
        }
    }

    // Given once and since taken by the mod: Ctrl+H.
    private static final Extra WITHDRAWN = new Extra(2, Keymap.Actions.mission_endTurn_3, KeyChord.of(36).ctrl());

    private final StringSetting had;
    private Object checked;

    GameKeyScheme(StringSetting had) {
        this.had = had;
    }

    /** Whether the player now signed in has just had their keys; asked every frame. */
    boolean tick() {
        PlayerModel player = player();
        if (player == null || player.id.equals(checked)) {
            return false;
        }
        checked = player.id;
        int before = had(player.id.toString());
        if (before >= LATEST) {
            return false;
        }
        List<Extra> missing = missing(before);
        if (before == WITHDRAWN.since) {
            withdraw();
        }
        give(missing);
        mark(player.id.toString());
        return !missing.isEmpty();
    }

    private static PlayerModel player() {
        LegacyViewDependencies d = Game.root();
        return d == null || d.context == null || d.context.account == null ? null : d.context.account.player();
    }

    private static Keymap keymap() {
        return Game.root().context.keymap;
    }

    // ---- what is there and what is not ----

    /** The game's default keys of an action, and those added. */
    public static List<KeyChord> defaults(Keymap.Actions action) {
        List<KeyChord> out = GameKeys.chords(Keymap.DEFAULT().actionToShortcuts.get(action));
        for (Extra extra : EXTRAS) {
            if (extra.action == action) {
                out.add(extra.chord);
            }
        }
        return out;
    }

    /** Whether some could be put back now. While the options are open their Cancel would undo it. */
    public static boolean incomplete() {
        for (IPopUp popup : Game.popups()) {
            if (popup instanceof OptionsDialog) {
                return false;
            }
        }
        return player() != null && !missing(0).isEmpty();
    }

    public static void complete() {
        give(missing(0));
    }

    // Those added since, but for what the action has and what the player uses in the same place for something else.
    private static List<Extra> missing(int before) {
        List<Extra> out = new ArrayList<Extra>();
        for (Extra extra : EXTRAS) {
            if (extra.since > before && !uses(extra.action, extra.chord) && !elsewhere(extra)) {
                out.add(extra);
            }
        }
        return out;
    }

    private static boolean uses(Keymap.Actions action, KeyChord chord) {
        return GameKeys.chords(keymap().actionToShortcuts.get(action)).contains(chord);
    }

    private static boolean elsewhere(Extra extra) {
        for (Keymap.Actions other : Keymap.Actions.values()) {
            if (other != extra.action && uses(other, extra.chord)
                    && !Collections.disjoint(GameKeys.places(other), GameKeys.places(extra.action))) {
                return true;
            }
        }
        return false;
    }

    private static void withdraw() {
        Array<Keymap.Keystroke> strokes = keymap().actionToShortcuts.get(WITHDRAWN.action);
        for (int i = strokes == null ? -1 : strokes.size - 1; i >= 0; i--) {
            Array<Keymap.Keystroke> one = new Array<Keymap.Keystroke>();
            one.add(strokes.get(i));
            if (GameKeys.chords(one).contains(WITHDRAWN.chord)) {
                strokes.removeIndex(i);
                keymap().propertyChanged("actionToShortcuts");
                Game.root().dataContext.saveConfiguration(player(), "keymap", keymap());
            }
        }
    }

    // Last, so that the game goes on showing its own.
    private static void give(List<Extra> extras) {
        if (extras.isEmpty()) {
            return;
        }
        for (Extra extra : extras) {
            Array<Keymap.Keystroke> strokes = keymap().actionToShortcuts.get(extra.action);
            if (strokes == null) {
                strokes = new Array<Keymap.Keystroke>();
                keymap().actionToShortcuts.put(extra.action, strokes);
            }
            strokes.add(GameKeys.stroke(extra.chord));
        }
        keymap().propertyChanged("actionToShortcuts");
        Game.root().dataContext.saveConfiguration(player(), "keymap", keymap());
    }

    // ---- who has had them ----

    private int had(String id) {
        for (String entry : had.get().split(",")) {
            if (entry.startsWith(id + "=")) {
                try {
                    return Integer.parseInt(entry.substring(id.length() + 1));
                } catch (NumberFormatException e) {
                    wm.contracts.WmLog.error("game keys: unreadable mark " + entry, e);
                }
            }
        }
        return 0;
    }

    private void mark(String id) {
        StringBuilder out = new StringBuilder(id + "=" + LATEST);
        for (String entry : had.get().split(",")) {
            if (!entry.isEmpty() && !entry.startsWith(id + "=")) {
                out.append(',').append(entry);
            }
        }
        had.set(out.toString());
    }
}
