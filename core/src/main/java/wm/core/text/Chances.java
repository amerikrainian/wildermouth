package wm.core.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * What an action may do to one it touches, each thing with its chance, told
 * as the game's own card groups them: the likeliest and weightiest first,
 * things as likely as each other behind one percentage.
 */
public final class Chances {
    private static final class Group {
        final int percent;
        float weight;
        final float chance;
        final List<String> things = new ArrayList<String>();

        Group(float chance) {
            this.chance = chance;
            this.percent = percent(chance);
        }
    }

    private final List<Group> groups = new ArrayList<Group>();

    /** As the game rounds them: down. */
    private static int percent(float chance) {
        return (int) Math.floor(Math.max(0f, Math.min(1f, chance)) * 100 + 0.001f);
    }

    /** Nothing where there is no chance of it, or no word for it. */
    public void add(float chance, float weight, String thing) {
        if (chance <= 0 || thing == null || thing.isEmpty()) {
            return;
        }
        for (Group g : groups) {
            if (g.percent == percent(chance)) {
                g.things.add(thing);
                g.weight += weight;
                return;
            }
        }
        Group g = new Group(chance);
        g.things.add(thing);
        g.weight = 1 + weight;
        groups.add(g);
    }

    public boolean isEmpty() {
        return groups.isEmpty();
    }

    /** "87%, 6 damage, 42%, gains Pinned"; always: the first percentage is said even where it is certain. */
    public List<String> told(boolean always) {
        List<Group> sorted = new ArrayList<Group>(groups);
        Collections.sort(sorted, new Comparator<Group>() {
            @Override
            public int compare(Group a, Group b) {
                return Float.compare(b.weight * b.chance, a.weight * a.chance);
            }
        });
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < sorted.size(); i++) {
            Group g = sorted.get(i);
            if (g.percent < 100 || always && i == 0 || sorted.size() > 1) {
                out.add(g.percent + "%");
            }
            out.addAll(g.things);
        }
        return out;
    }
}
