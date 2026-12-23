package wm.core.input;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import wm.contracts.WmLog;

/**
 * The player's own keys. What each action is registered with are its
 * defaults; only actions the player changed are saved, so a new default
 * reaches everyone who never touched that action. Where a new default meets a
 * key the player gave to something else, the player's stands.
 *
 * <p>Saved as one line, {@code points.next=56 ctrl+72;help=} (no key at all);
 * an entry for an action there is none of is kept.
 */
public final class KeyBindings {
    private final InputRegistry registry;
    private final Consumer<String> writer;
    private final Map<InputAction, List<KeyChord>> defaults = new LinkedHashMap<InputAction, List<KeyChord>>();
    private final Map<String, String> changed = new LinkedHashMap<String, String>();

    /** Takes over the registry's actions as they are, saved keys put in. writer gets every change. */
    public KeyBindings(InputRegistry registry, String saved, Consumer<String> writer) {
        this.registry = registry;
        this.writer = writer;
        for (InputAction action : registry.actions()) {
            defaults.put(action, new ArrayList<KeyChord>(action.chords()));
        }
        for (String entry : saved.split(";")) {
            int eq = entry.indexOf('=');
            if (eq > 0) {
                changed.put(entry.substring(0, eq), entry.substring(eq + 1));
            }
        }
        apply();
    }

    /** Take over an action registered since, without keys: its defaults, unless the player gave it others. */
    public void track(InputAction action, List<KeyChord> itsDefaults) {
        defaults.put(action, new ArrayList<KeyChord>(itsDefaults));
        apply();
    }

    /** An action taken away for good, and the keys the player gave it. */
    public void forget(InputAction action) {
        defaults.remove(action);
        changed.remove(action.id);
        apply();
        writer.accept(save());
    }

    /** The actions whose keys can be changed. */
    public List<InputAction> actions() {
        List<InputAction> out = new ArrayList<InputAction>();
        for (InputAction action : registry.actions()) {
            if (!action.isFixed()) {
                out.add(action);
            }
        }
        return out;
    }

    public boolean isDefault(InputAction action) {
        return same(action.chords(), defaults.get(action));
    }

    public List<KeyChord> defaults(InputAction action) {
        return new ArrayList<KeyChord>(defaults.get(action));
    }

    /** Its default keys as spoken; empty where it has none. */
    public String defaultsDisplay(InputAction action) {
        StringBuilder out = new StringBuilder();
        for (KeyChord chord : defaults.get(action)) {
            out.append(out.length() > 0 ? ", " : "").append(chord.display(9));
        }
        return out.toString();
    }

    // ---- changes ----

    /** Give it a key, in place of another or, with null, beside those it has. */
    public void set(InputAction action, KeyChord old, KeyChord chord) {
        List<KeyChord> now = new ArrayList<KeyChord>(action.chords());
        int at = old == null ? -1 : now.indexOf(old);
        if (at >= 0) {
            now.set(at, chord);
        } else {
            now.add(chord);
        }
        change(action, now);
    }

    public boolean canRemove(InputAction action) {
        return !action.isKept() || action.chords().size() > 1;
    }

    public void remove(InputAction action, KeyChord chord) {
        if (canRemove(action)) {
            List<KeyChord> now = new ArrayList<KeyChord>(action.chords());
            now.remove(chord);
            change(action, now);
        }
    }

    /** Back to its defaults, but for those another action has been given meanwhile. */
    public void reset(InputAction action) {
        changed.remove(action.id);
        apply();
        writer.accept(save());
    }

    public void resetAll() {
        changed.clear();
        apply();
        writer.accept(save());
    }

    private void change(InputAction action, List<KeyChord> now) {
        if (same(now, defaults.get(action))) {
            changed.remove(action.id);
        } else {
            StringBuilder keys = new StringBuilder();
            for (KeyChord chord : now) {
                keys.append(keys.length() > 0 ? " " : "").append(chord.save());
            }
            changed.put(action.id, keys.toString());
        }
        apply();
        writer.accept(save());
    }

    // ---- who has a key ----

    /** The other action that has this key where the action can act too; or null. */
    public InputAction holder(InputAction action, KeyChord chord) {
        for (InputAction other : registry.actions()) {
            if (other != action && other.meets(action) && other.has(chord)) {
                return other;
            }
        }
        return null;
    }

    /** The other actions that have this key, each only where the action cannot act. */
    public List<InputAction> elsewhere(InputAction action, KeyChord chord) {
        List<InputAction> out = new ArrayList<InputAction>();
        for (InputAction other : registry.actions()) {
            if (other != action && !other.meets(action) && other.has(chord)) {
                out.add(other);
            }
        }
        return out;
    }

    /** Whether it has this key itself. */
    public static boolean has(InputAction action, KeyChord chord) {
        return action.has(chord);
    }

    // ---- the table from what is saved ----

    // The kept actions first, then the player's own keys, then the defaults: a key goes to the first that wants it.
    private void apply() {
        List<InputAction> done = new ArrayList<InputAction>();
        for (int pass = 0; pass < 3; pass++) {
            for (InputAction action : registry.actions()) {
                boolean own = !action.isFixed() && changed.containsKey(action.id);
                if ((action.isKept() || action.isFixed() ? 0 : own ? 1 : 2) != pass) {
                    continue;
                }
                List<KeyChord> keys = own ? parse(action) : defaults.get(action);
                if (keys.isEmpty() && action.isKept()) {
                    keys = defaults.get(action);
                }
                action.setChords(unclaimed(action, keys, done));
                done.add(action);
            }
        }
    }

    private static List<KeyChord> unclaimed(InputAction action, List<KeyChord> keys, List<InputAction> done) {
        List<KeyChord> out = new ArrayList<KeyChord>();
        for (KeyChord chord : keys) {
            boolean free = true;
            for (InputAction other : done) {
                free &= !(other.meets(action) && other.has(chord));
            }
            if (free) {
                out.add(chord);
            }
        }
        return out;
    }

    private List<KeyChord> parse(InputAction action) {
        List<KeyChord> out = new ArrayList<KeyChord>();
        for (String one : changed.get(action.id).split(" ")) {
            KeyChord chord = one.isEmpty() ? null : KeyChord.parse(one);
            if (chord != null) {
                out.add(chord);
            } else if (!one.isEmpty()) {
                WmLog.error("keys: " + action.id + " has an unreadable key, " + one, null);
            }
        }
        return out;
    }

    private String save() {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> e : changed.entrySet()) {
            out.append(out.length() > 0 ? ";" : "").append(e.getKey()).append('=').append(e.getValue());
        }
        return out.toString();
    }

    private static boolean same(List<KeyChord> a, List<KeyChord> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (KeyChord one : a) {
            boolean found = false;
            for (KeyChord other : b) {
                found |= one.sameChord(other);
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }
}
