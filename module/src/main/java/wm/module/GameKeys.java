package wm.module;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.options.Keymap;

import wm.core.input.InputAction;
import wm.core.input.KeyChord;
import wm.core.input.KeyNames;
import wm.core.input.Place;
import wm.module.screens.Actors;

/** The game's own keys, as the player has them set in its options. */
public final class GameKeys {
    private GameKeys() {
    }

    /** What the player's keyboard prints on a key. */
    static final IntFunction<String> LAYOUT = new IntFunction<String>() {
        @Override
        public String apply(int code) {
            LegacyViewDependencies d = Game.root();
            return d == null || d.gameStrings == null ? null : d.gameStrings.getSimpleKeystroke(code);
        }
    };

    /** What the game does with a key, by its names, where the action answers it instead. */
    public static List<String> covered(InputAction action, KeyChord chord) {
        List<String> out = new ArrayList<String>();
        LegacyViewDependencies d = Game.root();
        if (d == null || d.context == null || d.context.keymap == null) {
            return out;
        }
        for (Keymap.Actions its : Keymap.Actions.values()) {
            Array<Keymap.Keystroke> strokes = d.context.keymap.actionToShortcuts.get(its);
            for (int i = 0; strokes != null && i < strokes.size; i++) {
                Keymap.Keystroke stroke = strokes.get(i);
                if (stroke == null || !meets(action, its, chord)) {
                    continue;
                }
                KeyChord theirs = KeyChord.of(stroke.key, stroke.shiftModifier, stroke.controlModifier,
                        stroke.altModifier);
                String name = name(d, its.name());
                if (name != null && !name.isEmpty() && chord.covers(theirs)
                        && (!action.isExact() || theirs.covers(chord)) && !out.contains(name)) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    // Several keys for one thing ("mission_endTurn_2") go by the first one's name.
    private static String name(LegacyViewDependencies d, String id) {
        String name = Actors.clean(d.gameStrings.dynamicOptional("options.keymap_action." + id));
        return name != null && !name.isEmpty() || !id.matches(".*_[2-9]") ? name
                : Actors.clean(d.gameStrings.dynamicOptional(
                        "options.keymap_action." + id.substring(0, id.length() - 1) + "1"));
    }

    // Whether the game listens for it where the action can act. Its developers' tools are nobody's loss.
    private static boolean meets(InputAction action, Keymap.Actions its, KeyChord chord) {
        String name = its.name();
        if (name.startsWith("editor") || name.startsWith("combatLab") || name.startsWith("tool")
                || its == Keymap.Actions.global_showTextureInspector) {
            return false;
        }
        boolean map = action.places().contains(Place.MAP);
        boolean mission = action.places().contains(Place.MISSION);
        if (name.startsWith("mission")) {
            return mission;
        }
        if (name.startsWith("camera")) {
            return map || mission;
        }
        if (name.startsWith("campaign_eventDialog") || name.startsWith("comics") || name.startsWith("menu")
                || name.startsWith("partySelect") || name.startsWith("legacyBrowser")) {
            // In menus a bare letter was never the game's: the search has it.
            return action.places().contains(Place.MENU) && !(KeyNames.isLetter(chord.keycode) && !chord.ctrl && !chord.alt);
        }
        return name.startsWith("global") || map;
    }
}
