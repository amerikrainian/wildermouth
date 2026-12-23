package wm.core.input;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import wm.contracts.WmLog;
import wm.core.loc.Loc;
import wm.core.nav.NavAction;

/**
 * One key of the mod's own: what it stands for, the chords bound to it, and
 * either the navigator action it sends or its own handler. The single source
 * for the input processor (chord to action), the key help (label and spoken
 * chord) and the dev driver. The game's hotkeys are not here: they are the
 * game's, reached by fall-through, and screens offer them to the key help
 * from live state ({@code AccessScreen.keys()}).
 */
public final class InputAction {
    public final String id;

    /** The action's label in the "ui" table: what the key does. */
    public final String labelKey;

    /** The navigator action this key sends, or null for a handler action. */
    public final NavAction nav;

    private final List<KeyChord> chords = new ArrayList<KeyChord>();
    private final List<KeyChord> aliases = new ArrayList<KeyChord>();
    private IntConsumer handler;
    private BooleanSupplier available;
    private IntSupplier digitCount;
    private boolean overOverlay;
    private boolean unlisted;
    private BooleanSupplier yields;
    private boolean exact;
    private boolean fixed;
    private boolean kept;
    private Set<Place> places = EnumSet.allOf(Place.class);
    private String group;
    private Supplier<String> name;
    private BooleanSupplier otherwise;
    private String otherLabelKey;

    private InputAction(String id, String labelKey, NavAction nav) {
        this.id = id;
        this.labelKey = labelKey;
        this.nav = nav;
    }

    public static InputAction nav(NavAction nav, String labelKey) {
        return new InputAction("nav." + nav.name(), labelKey, nav);
    }

    public static InputAction of(String id, String labelKey) {
        return new InputAction(id, labelKey, null);
    }

    public InputAction bind(KeyChord chord) {
        chords.add(chord);
        return this;
    }

    /** A second key for the same action that the key help leaves unsaid (Numpad Enter). */
    public InputAction alias(KeyChord chord) {
        aliases.add(chord);
        return this;
    }

    /** What the key help calls it where it does something else: the review keys look over a map there. */
    public InputAction labelWhere(BooleanSupplier where, String key) {
        otherwise = where;
        otherLabelKey = key;
        return this;
    }

    /** A label of its own making, in place of one from the "ui" table. */
    public InputAction named(Supplier<String> says) {
        name = says;
        return this;
    }

    /** What it does, as things stand. */
    public String label() {
        return otherwise != null && otherwise.getAsBoolean() ? Loc.get("ui", otherLabelKey) : title();
    }

    /** What it does, wherever the player is: its name among the keys to change. */
    public String title() {
        return name != null ? name.get() : Loc.get("ui", labelKey);
    }

    /** The only places it can act in; without this, everywhere. */
    public InputAction at(Place first, Place... more) {
        places = EnumSet.of(first, more);
        return this;
    }

    public Set<Place> places() {
        return Collections.unmodifiableSet(places);
    }

    boolean meets(InputAction other) {
        return !Collections.disjoint(places, other.places);
    }

    /** The group it is listed in among the keys to change: a label in the "ui" table. */
    public InputAction group(String key) {
        group = key;
        return this;
    }

    public String group() {
        return group;
    }

    /** Held modifiers it does not ask for make it another key, not this one. */
    public InputAction exact() {
        exact = true;
        return this;
    }

    public boolean isExact() {
        return exact;
    }

    /** Its keys cannot be changed. */
    public InputAction fixed() {
        fixed = true;
        return this;
    }

    public boolean isFixed() {
        return fixed;
    }

    /** Always has a key: without one there is no way back to the menu that gives it one. */
    public InputAction kept() {
        kept = true;
        return this;
    }

    public boolean isKept() {
        return kept;
    }

    /** The handler; its argument is the digit's index for a digits chord, else -1. */
    public InputAction handle(IntConsumer h) {
        handler = h;
        return this;
    }

    /**
     * Where the key applies, asked at the key press and when the key help
     * opens: a glance is live only where its fact is on screen. Absent =
     * always.
     */
    public InputAction when(BooleanSupplier a) {
        available = a;
        return this;
    }

    /**
     * Where the key does not apply, the press is the game's: for a key the
     * game binds elsewhere (the plain digits), which a gated key would
     * otherwise swallow.
     */
    public InputAction yieldsToGame() {
        return yieldsWhere(new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return true;
            }
        });
    }

    /** As above, but only there: elsewhere a press that does nothing stays the mod's. */
    public InputAction yieldsWhere(BooleanSupplier where) {
        yields = where;
        return this;
    }

    public boolean isYieldingToGame() {
        return yields != null && yields.getAsBoolean();
    }

    /** For a digits chord: how many digits answer right now ("1 to 5"). */
    public InputAction digitCount(IntSupplier count) {
        digitCount = count;
        return this;
    }

    /** Still answers while an overlay of the mod's own holds every other key. */
    public InputAction overOverlay() {
        overOverlay = true;
        return this;
    }

    /** Left out of the key help (the help's own key). */
    public InputAction unlisted() {
        unlisted = true;
        return this;
    }

    public boolean worksOverOverlay() {
        return overOverlay;
    }

    public boolean isUnlisted() {
        return unlisted;
    }

    public boolean hasCondition() {
        return available != null;
    }

    /** A digits family has no single action to run from the key help. */
    public boolean isDigitFamily() {
        for (KeyChord c : chords) {
            if (c.isDigits()) {
                return true;
            }
        }
        return false;
    }

    public boolean isAvailable() {
        if (available == null) {
            return true;
        }
        try {
            return available.getAsBoolean();
        } catch (Throwable t) {
            WmLog.error("input action " + id + ": availability check failed", t);
            return false;
        }
    }

    public void perform(int digit) {
        handler.accept(digit);
    }

    /** The bound chords, aliases left out. */
    public List<KeyChord> chords() {
        return Collections.unmodifiableList(chords);
    }

    void setChords(List<KeyChord> now) {
        List<KeyChord> copy = new ArrayList<KeyChord>(now);
        chords.clear();
        chords.addAll(copy);
    }

    List<KeyChord> aliases() {
        return aliases;
    }

    boolean has(KeyChord chord) {
        for (KeyChord mine : allChords()) {
            if (mine.sameChord(chord)) {
                return true;
            }
        }
        return false;
    }

    List<KeyChord> allChords() {
        List<KeyChord> all = new ArrayList<KeyChord>(chords);
        all.addAll(aliases);
        return all;
    }

    /** The bound chords as spoken, aliases left out. */
    public String keysDisplay() {
        int count = digitCount != null ? digitCount.getAsInt() : 9;
        StringBuilder sb = new StringBuilder();
        for (KeyChord c : chords) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(c.display(count));
        }
        return sb.toString();
    }
}
