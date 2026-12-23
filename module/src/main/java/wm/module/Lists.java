package wm.module;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.input.KeyBindings;
import wm.core.input.KeyChord;
import wm.core.input.Place;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.core.nav.QuickLists;
import wm.core.nav.Scanner;
import wm.core.settings.StringSetting;
import wm.module.screens.OverlandScreen;
import wm.module.screens.PointsScreen;
import wm.module.world.Board;
import wm.module.world.Lands;

/**
 * The quick lists with their names and keys: each list has a key action to
 * step on and one to step back, made and taken away with it.
 */
public final class Lists {
    public static final String MISSION = "mission";
    public static final String MAP = "map";
    public static final String GROUP = "keys.lists";

    private static final String DEFAULTS = "1 mission=heroes map=heroes;2 mission=enemies map=threats;"
            + "3 mission=goals,escape,rewards,interfused,doors map=goals,sites";
    private static final int COMMA = 55;
    private static final int PERIOD = 56;
    private static final int SLASH = 76;

    private final QuickLists lists = new QuickLists(DEFAULTS);
    private final StringSetting saved;
    private final GraphNavigator nav;
    private InputRegistry registry;
    private KeyBindings keys;

    Lists(StringSetting saved, GraphNavigator nav) {
        this.saved = saved;
        this.nav = nav;
        lists.load(saved.get());
    }

    void setKeys(InputRegistry registry, KeyBindings keys) {
        this.registry = registry;
        this.keys = keys;
        for (QuickLists.Entry e : lists.all()) {
            track(e);
        }
    }

    public QuickLists lists() {
        return lists;
    }

    /** What a place's points can be listed by, in the scanner's order. */
    public static List<String> categories(String place) {
        List<String> out = new ArrayList<String>();
        if (place.equals(MISSION)) {
            for (Board.Interest what : Board.Interest.values()) {
                out.add(what.name());
            }
        } else {
            for (Lands.Interest why : Lands.Interest.values()) {
                if (why != Lands.Interest.incursions) { // a route, gone along in its own order
                    out.add(why.name());
                }
            }
        }
        return out;
    }

    public static String category(String place, String category) {
        return Loc.get("ui", (place.equals(MISSION) ? "battle.points." : "overland.points.") + category);
    }

    // ---- names ----

    /**
     * The name the player gave it, else what it holds, where the player is or, in the menus, anywhere: "Goals, Doors", "Goals, Rewards and 3 more".
     */
    public String name(QuickLists.Entry e) {
        if (!e.name().isEmpty()) {
            return e.name();
        }
        Object screen = nav.screen();
        Set<String> names = new LinkedHashSet<String>();
        for (String place : Arrays.asList(MISSION, MAP)) {
            boolean other = screen instanceof PointsScreen && screen instanceof OverlandScreen != place.equals(MAP);
            for (String category : categories(place)) {
                if (!other && e.in(place).contains(category)) {
                    names.add(category(place, category));
                }
            }
        }
        names.addAll(e.words());
        return names.isEmpty() ? Loc.get("ui", "lists.empty") : shortened(names);
    }

    private static String shortened(Collection<String> names) {
        List<String> all = new ArrayList<String>(names);
        int shown = all.size() > 3 ? 2 : all.size();
        StringBuilder out = new StringBuilder();
        for (String one : all.subList(0, shown)) {
            out.append(out.length() > 0 ? ", " : "").append(one);
        }
        return shown == all.size() ? out.toString()
                : Loc.get("ui", "lists.more", "names", out.toString(), "n", all.size() - shown);
    }

    // ---- changes ----

    public QuickLists.Entry add() {
        QuickLists.Entry e = lists.add();
        track(e);
        save();
        return e;
    }

    public void delete(QuickLists.Entry e) {
        lists.remove(e);
        for (int step : new int[] {1, -1}) {
            InputAction action = action(e, step);
            registry.remove(action);
            keys.forget(action);
        }
        save();
    }

    public void toggle(QuickLists.Entry e, String place, String category) {
        lists.toggle(e, place, category);
        save();
    }

    public void rename(QuickLists.Entry e, String name) {
        lists.rename(e, name);
        save();
    }

    /** False: it is blank, or the list has it. */
    public boolean addWord(QuickLists.Entry e, String word) {
        boolean added = lists.addWord(e, word);
        save();
        return added;
    }

    public void removeWord(QuickLists.Entry e, String word) {
        lists.removeWord(e, word);
        save();
    }

    public boolean isDefault() {
        boolean all = lists.isDefault();
        for (QuickLists.Entry e : lists.all()) {
            all &= keys.isDefault(action(e, 1)) && keys.isDefault(action(e, -1));
        }
        return all;
    }

    /** Back to the lists everyone starts with, and their keys. */
    public void reset() {
        for (QuickLists.Entry e : lists.all()) {
            delete(e);
        }
        lists.reset();
        for (QuickLists.Entry e : lists.all()) {
            track(e);
        }
        save();
    }

    private void save() {
        if (lists.isDefault()) {
            saved.reset(); // so that new defaults reach whoever has the old ones
        } else {
            saved.set(lists.save());
        }
    }

    // ---- keys ----

    private static String id(QuickLists.Entry e, int step) {
        return "list." + e.id + (step > 0 ? ".next" : ".prev");
    }

    public InputAction action(QuickLists.Entry e, int step) {
        return registry.find(id(e, step));
    }

    private void track(final QuickLists.Entry e) {
        int code = e.id == 1 ? COMMA : e.id == 2 ? PERIOD : e.id == 3 ? SLASH : 0;
        for (final int step : new int[] {1, -1}) {
            InputAction action = registry.register(InputAction.of(id(e, step), GROUP).group(GROUP)
                    .at(Place.MISSION, Place.MAP)
                    .named(new Supplier<String>() {
                        @Override
                        public String get() {
                            return Loc.get("ui", step > 0 ? "lists.next" : "lists.prev", "list", name(e));
                        }
                    })
                    .when(new BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            Scanner<?> scanner = scanner();
                            return scanner != null && scanner.lists(e.id);
                        }
                    })
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            scanner().list(e.id, step);
                        }
                    }).yieldsWhere(new BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return scanner() == null;
                        }
                    }).exact());
            KeyChord chord = KeyChord.of(code);
            keys.track(action, code == 0 ? Collections.<KeyChord>emptyList()
                    : Collections.singletonList(step > 0 ? chord : chord.shift()));
        }
    }

    private Scanner<?> scanner() {
        return nav.screen() instanceof PointsScreen ? ((PointsScreen) nav.screen()).scanner() : null;
    }
}
