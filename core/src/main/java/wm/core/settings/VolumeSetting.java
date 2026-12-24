package wm.core.settings;

import java.util.function.Supplier;

/**
 * A volume in percent. One under a master is saved as what it adds to or
 * takes from it, so moving the master moves them all and keeps them as far
 * apart as they were; what it reads is what is heard.
 */
public final class VolumeSetting extends Setting {
    public static final int MAX = 200;
    public static final int STEP = 10;
    private static final int DEFAULT = 100;

    private final VolumeSetting master;
    private Integer value; // under a master, the difference from it

    public VolumeSetting(String key, Supplier<String> label, VolumeSetting master) {
        super(key, label);
        this.master = master;
    }

    public int get() {
        return master == null ? clamp(value != null ? value : DEFAULT) : clamp(master.get() + (value != null ? value : 0));
    }

    /** False at the end it would pass. */
    public boolean adjust(int steps) {
        int next = clamp(get() + steps * STEP);
        if (next == get()) {
            return false;
        }
        value = master == null ? next : next - master.get();
        changed();
        return true;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(MAX, v));
    }

    @Override
    String save() {
        return value == null ? null : value.toString();
    }

    @Override
    void load(String saved) {
        try {
            value = Integer.parseInt(saved.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + saved);
        }
    }

    @Override
    public void reset() {
        value = null;
        changed();
    }

    @Override
    public boolean isSet() {
        return value != null;
    }
}
