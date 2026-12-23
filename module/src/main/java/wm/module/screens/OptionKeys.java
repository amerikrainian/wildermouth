package wm.module.screens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.options.Keymap;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.menu.OptionsDialog;

import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.input.KeyChord;
import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.GameKeys;

/**
 * The game's own keys on its options' Controls page. It draws them as boxes
 * beside an X each, with no words to tell what is what: here a line for each
 * action with its keys, by the game's sections, and Enter to change them on
 * the page the mod's keys have. A change is the game's own, saved by its Done.
 *
 * <p>Its Cancel does not undo one: any change builds the dialog anew, and that
 * takes the changed keys for the ones to go back to. So the keys, and what it
 * wrote down to go back to, are put back ({@link #giveUp}) before it cancels.
 */
public final class OptionKeys {
    private static OptionsDialog changing;
    private static Map<Keymap.Actions, Array<Keymap.Keystroke>> before;
    private static String raw; // the same as the dialog wrote it down

    private OptionKeys() {
    }

    /** The options are about to be cancelled: the keys as they were when the dialog opened. */
    public static void giveUp() {
        if (before != null && Game.popups().contains(changing)) {
            // Not announced: that builds the dialog anew under the very press. Its own Cancel does so next.
            Game.root().context.keymap.actionToShortcuts.putAll(before);
            Array<OptionButton<?>> tabs = Game.field(changing, OptionsDialog.class, "tabButtons");
            for (OptionButton<?> button : tabs) {
                Object tab = button.getUserData();
                if (Game.field(tab, tab.getClass(), "config") instanceof Keymap) {
                    Game.set(tab, tab.getClass(), "before", raw);
                }
            }
        }
        changing = null;
        before = null;
    }

    private static void remember(OptionsDialog p) {
        if (changing == p) {
            return;
        }
        changing = p;
        raw = Game.field(tab(p), tab(p).getClass(), "before");
        before = new HashMap<Keymap.Actions, Array<Keymap.Keystroke>>();
        for (Map.Entry<Keymap.Actions, Array<Keymap.Keystroke>> e : keymap(p).actionToShortcuts.entrySet()) {
            before.put(e.getKey(), new Array<Keymap.Keystroke>(e.getValue()));
        }
    }

    /** The table of keys, while that page is up; or null. */
    static Actor table(OptionsDialog p) {
        Table interior = Game.field(p, OptionsDialog.class, "interior");
        if (keymap(p) == null || interior == null || interior.getChildren().size == 0) {
            return null;
        }
        Actor last = interior.getChildren().peek();
        return last instanceof Group ? last : null;
    }

    private static Object tab(OptionsDialog p) {
        return Game.field(p, OptionsDialog.class, "currentTab");
    }

    private static Keymap keymap(OptionsDialog p) {
        Object tab = tab(p);
        Object config = tab == null ? null : Game.field(tab, tab.getClass(), "config");
        return config instanceof Keymap ? (Keymap) config : null;
    }

    static void emit(GraphBuilder b, final OptionsDialog p, final KeysScreen keys) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        remember(p);
        b.beginStop("keyboard");
        String section = null;
        for (final Keymap.Actions action : Keymap.Actions.values()) {
            String name = Actors.clean(d.gameStrings.dynamicOptional("options.keymap_action." + action.name()));
            if (name == null || name.isEmpty()) {
                continue; // the game leaves these out: more keys of the one before
            }
            String in = section(action.name());
            if (!in.equals(section)) {
                if (section != null) {
                    b.popContext();
                }
                section = in;
                b.setRegion(section);
                String heading = Actors.clean(d.gameStrings.dynamicOptional("options.keymap_category." + section));
                b.pushContext(heading == null || heading.isEmpty() ? section : heading);
            }
            final KeyTarget target = target(p, action, name);
            new MenuNodes(b, null).button(ControlId.structural(CompositeKey.of("gamekey", action.name())),
                    Loc.get("ui", "help.row", "label", name, "keys", KeysScreen.keysOf(target)), new Runnable() {
                        @Override
                        public void run() {
                            keys.open(target);
                        }
                    });
        }
        if (section != null) {
            b.popContext();
        }
        b.setRegion(null);
    }

    // As OptionsDialog.buildKeymapInterface sorts them.
    private static String section(String name) {
        if (name.startsWith("campaign_eventDialogChoice")) {
            return "comics";
        }
        if (name.equals("menu_legacyBrowserForget")) {
            return "legacyBrowser";
        }
        String in = name.contains("_") ? name.substring(0, name.indexOf('_')) : name;
        if (in.equals("hud") || in.equals("doomTrack")) {
            return "campaign";
        }
        return GameKeys.forEditors(name) ? "editor" : in;
    }

    private static KeyTarget target(final OptionsDialog p, final Keymap.Actions action, final String name) {
        return new KeyTarget() {
            private Array<Keymap.Keystroke> strokes() {
                return keymap(p).actionToShortcuts.get(action);
            }

            @Override
            public String title() {
                return name;
            }

            @Override
            public List<KeyChord> chords() {
                return GameKeys.chords(strokes());
            }

            @Override
            public List<KeyChord> defaults() {
                return GameKeys.chords(Keymap.DEFAULT().actionToShortcuts.get(action));
            }

            private int at(KeyChord chord) {
                Array<Keymap.Keystroke> all = strokes();
                for (int i = 0; chord != null && i < all.size; i++) {
                    if (all.get(i) != null && GameKeys.chord(all.get(i)).equals(chord)) {
                        return i;
                    }
                }
                return -1;
            }

            @Override
            public void set(KeyChord old, KeyChord chord) {
                Keymap.Keystroke stroke = new Keymap.Keystroke();
                stroke.key = chord.keycode;
                stroke.shiftModifier = chord.shift;
                stroke.controlModifier = chord.ctrl;
                stroke.altModifier = chord.alt;
                int at = at(old);
                if (at >= 0) {
                    strokes().set(at, stroke);
                } else {
                    strokes().add(stroke);
                }
                changed(p);
            }

            @Override
            public boolean canRemove() {
                return true;
            }

            @Override
            public void remove(KeyChord chord) {
                int at = at(chord);
                if (at >= 0) {
                    strokes().removeIndex(at);
                    changed(p);
                }
            }

            @Override
            public List<String> reset() {
                keymap(p).actionToShortcuts.put(action,
                        new Array<Keymap.Keystroke>(Keymap.DEFAULT().actionToShortcuts.get(action)));
                changed(p);
                return new ArrayList<String>();
            }

            @Override
            public String taken(KeyChord chord) {
                return null; // the game lets several have one key, and does so itself
            }

            @Override
            public List<String> also(KeyChord chord) {
                return GameKeys.also(action, chord);
            }
        };
    }

    // What the game's own X and Add do after a change.
    private static void changed(OptionsDialog p) {
        Object tab = tab(p);
        Game.set(p, OptionsDialog.class, "unsavedChanges", true);
        Game.set(tab, tab.getClass(), "gameOptionsChanged", true);
        keymap(p).propertyChanged("actionToShortcuts");
        Game.call(p, OptionsDialog.class, "selectTab", tab);
    }
}
