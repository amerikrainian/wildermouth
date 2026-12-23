package wm.module;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.Disableable;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.ui.AbilityButton;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.mission.ui.PortraitCard;
import com.worldwalkergames.legacy.game.common.ui.UnitPortraits;
import com.worldwalkergames.legacy.game.mission.InputActionBus;
import com.worldwalkergames.legacy.input.GlobalInputProcessor;
import com.worldwalkergames.legacy.options.Keymap;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.input.KeyChord;
import wm.core.input.KeyNames;
import wm.core.input.Place;
import wm.core.loc.Loc;
import wm.core.nav.KeyOffer;
import wm.module.screens.AbilityNodes;
import wm.module.screens.Actors;
import wm.module.screens.OptionKeys;
import wm.module.world.Units;

/** The game's own keys, as the player has them set in its options. */
public final class GameKeys {
    private static InputRegistry ours;
    private static WmInput input;

    private GameKeys() {
    }

    static void setInput(InputRegistry registry, WmInput in) {
        ours = registry;
        input = in;
    }

    /** What the player's keyboard prints on a key. */
    static final IntFunction<String> LAYOUT = new IntFunction<String>() {
        @Override
        public String apply(int code) {
            LegacyViewDependencies d = Game.root();
            return d == null || d.gameStrings == null ? null : d.gameStrings.getSimpleKeystroke(code);
        }
    };

    private static Keymap keymap() {
        LegacyViewDependencies d = Game.root();
        return d == null || d.context == null ? null : d.context.keymap;
    }

    // ---- a press the game got ----

    private static final int ACTS_WITHIN = 10; // frames
    private static long pressed = -ACTS_WITHIN;

    /** The game has just been given a key. */
    static void pressed() {
        pressed = wm.contracts.Dispatcher.frameCount();
    }

    /** Whether what has changed now is likely the doing of a key the game was given. */
    public static boolean justPressed() {
        return wm.contracts.Dispatcher.frameCount() - pressed < ACTS_WITHIN;
    }

    // ---- keys ----

    public static KeyChord chord(Keymap.Keystroke stroke) {
        return KeyChord.of(stroke.key, stroke.shiftModifier, stroke.controlModifier, stroke.altModifier);
    }

    public static Keymap.Keystroke stroke(KeyChord chord) {
        Keymap.Keystroke stroke = new Keymap.Keystroke();
        stroke.key = chord.keycode;
        stroke.shiftModifier = chord.shift;
        stroke.controlModifier = chord.ctrl;
        stroke.altModifier = chord.alt;
        return stroke;
    }

    public static List<KeyChord> chords(Array<Keymap.Keystroke> strokes) {
        List<KeyChord> out = new ArrayList<KeyChord>();
        for (int i = 0; strokes != null && i < strokes.size; i++) {
            if (strokes.get(i) != null) {
                out.add(chord(strokes.get(i)));
            }
        }
        return out;
    }

    // ---- names and places ----

    // Several keys for one thing ("mission_endTurn_2") go by the first one's name, and the key any dialog
    // closes or confirms by, which has none, by that of the dialogs that name theirs.
    private static String name(String id) {
        LegacyViewDependencies d = Game.root();
        String of = id.equals("menu_closeDialog") ? "menu_customCloseDialog"
                : id.equals("menu_confirmDialog") ? "menu_customConfirmDialog" : id;
        String name = Actors.clean(d.gameStrings.dynamicOptional("options.keymap_action." + of));
        return name != null && !name.isEmpty() || !id.matches(".*_[2-9]") ? name
                : Actors.clean(d.gameStrings.dynamicOptional(
                        "options.keymap_action." + id.substring(0, id.length() - 1) + "1"));
    }

    /** Its developers' tools, which it lists apart. */
    public static boolean forEditors(String id) {
        return id.startsWith("editor") || id.startsWith("combatLab") || id.startsWith("tool")
                || id.equals("menu_confirmEditField") || id.equals("menu_closeEditField")
                || id.equals("menu_customConfirmBigDialog") || id.equals("global_showTextureInspector");
    }

    /** Where the game listens for it. */
    static Set<Place> places(Keymap.Actions its) {
        String id = its.name();
        if (its == Keymap.Actions.editor_undo) {
            return EnumSet.of(Place.MISSION); // a move taken back
        }
        if (forEditors(id)) {
            return EnumSet.noneOf(Place.class);
        }
        if (id.startsWith("global") || its == Keymap.Actions.hud_showCalamities) {
            return EnumSet.allOf(Place.class);
        }
        if (id.startsWith("mission_select") || id.equals("mission_clearSelectedAbility")
                || id.equals("mission_ensureHeroSelected")) {
            return EnumSet.of(Place.MISSION, Place.MAP, Place.ROAD); // the map has portraits and abilities too
        }
        if (id.startsWith("mission")) {
            return EnumSet.of(Place.MISSION);
        }
        if (id.startsWith("camera")) {
            return EnumSet.of(Place.MISSION, Place.MAP);
        }
        if (id.startsWith("campaign") && !id.startsWith("campaign_eventDialog")) {
            return EnumSet.of(Place.MAP, Place.ROAD);
        }
        return EnumSet.of(Place.MENU);
    }

    // In menus a bare letter was never the game's: the search has it, but for stories, which have no search.
    private static boolean searches(Keymap.Actions its, KeyChord chord) {
        return KeyNames.isLetter(chord.keycode) && !chord.ctrl && !chord.alt
                && places(its).equals(EnumSet.of(Place.MENU)) && !its.name().startsWith("comics");
    }

    private static boolean meets(InputAction action, Set<Place> places) {
        for (Place place : places) {
            if (action.places().contains(place)) {
                return true;
            }
        }
        return false;
    }

    // Whether a press of theirs is answered by ours.
    private static boolean answers(InputAction action, KeyChord mine, KeyChord theirs) {
        return mine.covers(theirs) && (!action.isExact() || theirs.covers(mine));
    }

    /** What the game does with a key, by its names, where the action answers it instead. */
    public static List<String> covered(InputAction action, KeyChord chord) {
        List<String> out = new ArrayList<String>();
        for (Keymap.Actions its : keymap() == null ? new Keymap.Actions[0] : Keymap.Actions.values()) {
            String name = meets(action, places(its)) ? name(its.name()) : null;
            for (KeyChord theirs : name == null || name.isEmpty() ? new ArrayList<KeyChord>()
                    : chords(keymap().actionToShortcuts.get(its))) {
                if (answers(action, chord, theirs) && !searches(its, theirs) && !out.contains(name)) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    /** What else answers to a key of the game's: more of the game's own, and the mod's, which go first. */
    public static List<String> also(Keymap.Actions its, KeyChord chord) {
        List<String> game = new ArrayList<String>();
        for (Keymap.Actions other : Keymap.Actions.values()) {
            Set<Place> both = EnumSet.copyOf(EnumSet.allOf(Place.class));
            both.retainAll(places(its));
            both.retainAll(places(other));
            String name = other == its || both.isEmpty() ? null : name(other.name());
            if (name != null && !name.isEmpty() && !name.equals(name(its.name())) && !game.contains(name)
                    && chords(keymap().actionToShortcuts.get(other)).contains(chord)) {
                game.add(name);
            }
        }
        List<String> mod = new ArrayList<String>();
        for (InputAction action : ours.actions()) {
            for (KeyChord mine : meets(action, places(its)) ? action.chords() : new ArrayList<KeyChord>()) {
                if (answers(action, mine, chord) && !mod.contains(action.title())) {
                    mod.add(action.title());
                }
            }
        }
        List<String> out = new ArrayList<String>();
        String key = chord.display(9);
        if (!game.isEmpty()) {
            out.add(Loc.get("ui", "keys.also", "key", key, "action", String.join(", ", game)));
        }
        if (!mod.isEmpty()) {
            out.add(Loc.get("ui", "keys.mod", "key", key, "action", String.join(", ", mod)));
        }
        if (searches(its, chord)) {
            out.add(Loc.get("ui", "keys.search", "key", key));
        }
        return out;
    }

    // ---- what the game listens for now ----

    /** The game's keys that would do something right now and reach it, by what they do. */
    public static List<KeyOffer> live() {
        List<KeyOffer> out = new ArrayList<KeyOffer>();
        if (keymap() == null) {
            return out;
        }
        for (final InputActionBus bus : buses()) {
            Map<Keymap.Actions, Array<Object>> all = Game.field(bus, InputActionBus.class, "listeners");
            for (final Keymap.Actions its : Keymap.Actions.values()) {
                Array<Object> listeners = all == null ? null : all.get(its);
                String keys = listeners == null || forEditors(its.name()) && its != Keymap.Actions.editor_undo ? ""
                        : reaching(its);
                String label = keys.isEmpty() ? null : label(its, listeners);
                if (label != null) {
                    out.add(new KeyOffer("game." + its.name(), keys, label, new Runnable() {
                        @Override
                        public void run() {
                            if (its == Keymap.Actions.menu_customCloseDialog) {
                                OptionKeys.giveUp();
                            }
                            pressed();
                            bus.dispatch(its);
                        }
                    }));
                }
            }
        }
        return out;
    }

    /** Its keys that get past the mod now; empty for none. */
    public static String reaching(Keymap.Actions its) {
        StringBuilder out = new StringBuilder();
        for (KeyChord chord : chords(keymap().actionToShortcuts.get(its))) {
            if (input.keeps(chord) == null) {
                out.append(out.length() > 0 ? ", " : "").append(chord.display(9));
            }
        }
        return out.toString();
    }

    // The popup's in front, else the screen's; and the one that hears everything.
    private static List<InputActionBus> buses() {
        List<InputActionBus> out = new ArrayList<InputActionBus>();
        List<IPopUp> popups = Game.popups();
        IPopUp top = popups.isEmpty() ? null : popups.get(popups.size() - 1);
        Object screen = Game.content();
        LegacyViewDependencies d = Game.dependencies();
        if (top != null) {
            out.add(top instanceof PopUp ? Game.<InputActionBus>field(top, PopUp.class, "actionBus") : null);
        } else if (screen != null) {
            // Where a screen has one of its own, as the Omenroad's, its keys go to that alone.
            for (java.lang.reflect.Field f : screen.getClass().getDeclaredFields()) {
                if (f.getType() == InputActionBus.class) {
                    out.add(Game.<InputActionBus>field(screen, screen.getClass(), f.getName()));
                }
            }
            if (out.isEmpty() && d != null && d.entities != null) {
                out.add(InputActionBus.in(d.entities));
            }
        }
        InputProcessor proc = Gdx.input.getInputProcessor();
        for (InputProcessor one : proc instanceof InputMultiplexer
                ? ((InputMultiplexer) proc).getProcessors().toArray(InputProcessor.class) : new InputProcessor[0]) {
            if (one instanceof GlobalInputProcessor) {
                out.add(((GlobalInputProcessor) one).actionBus);
            }
        }
        while (out.remove(null)) {
            continue;
        }
        return out;
    }

    // What it does here: the button it presses, the ability or unit it picks; null where it would do nothing.
    private static String label(Keymap.Actions its, Array<Object> listeners) {
        for (int i = 0; i < listeners.size; i++) {
            Object entry = listeners.get(i);
            Class<?> kind = entry.getClass();
            if (Game.field(entry, kind, "callback") == null && Game.field(entry, kind, "simpleCallback") == null) {
                continue; // only marked as in use, as the camera's are
            }
            Object owner = Game.field(entry, kind, "owner");
            String name = name(its.name());
            if (owner instanceof UnitPortraits && its.name().matches("mission_select(Hero|Enemy)\\d+")) {
                String who = unit((UnitPortraits) owner, its.name().contains("Hero"),
                        (Integer) Game.<Object>field(entry, kind, "userData"));
                return who == null ? null : Loc.get("ui", "help.game.select", "who", who);
            }
            if (its.name().matches("mission_(select.*Ability|endTurn).*")) {
                return ability(its);
            }
            if (owner instanceof Actor) {
                Actor a = (Actor) owner;
                if (!usable(a)) {
                    continue;
                }
                String said = a instanceof OptionButton ? Actors.joined(a) : null; // others hold more than a label
                return said != null && !said.isEmpty() ? said : name;
            }
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return null;
    }

    private static boolean usable(Actor a) {
        if (a.getStage() == null || a instanceof Disableable && ((Disableable) a).isDisabled()) {
            return false;
        }
        for (Actor at = a; at != null; at = at.getParent()) {
            if (!at.isVisible() || at.getTouchable() == Touchable.disabled) {
                return false;
            }
        }
        return true;
    }

    private static String unit(UnitPortraits portraits, boolean hero, int index) {
        Array<PortraitCard> cards = Game.field(portraits, UnitPortraits.class, hero ? "heroCards" : "enemyCards");
        LegacyViewDependencies d = Game.dependencies();
        Entity who = cards == null || index >= cards.size ? null : d.entities.entity(cards.get(index).getEntityId());
        return who == null ? null : Units.name(d, who);
    }

    private static String ability(Keymap.Actions its) {
        LegacyViewDependencies d = Game.dependencies();
        String shown = d.gameStrings.getFirstShortcut(keymap().actionToShortcuts.get(its));
        for (Stage s : Game.stages()) {
            AbilityButton button = ability(s.getRoot(), shown);
            if (button != null) {
                return button.isEnabled() ? AbilityNodes.name(d, button.getPotentialAction()) : null;
            }
        }
        return null;
    }

    private static AbilityButton ability(Actor in, String shortcut) {
        if (in instanceof AbilityButton) {
            return shortcut != null && shortcut.equals(((AbilityButton) in).shortcut) ? (AbilityButton) in : null;
        }
        if (in instanceof Group) {
            for (Actor child : ((Group) in).getChildren().toArray()) {
                AbilityButton found = ability(child, shortcut);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
