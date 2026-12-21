package wm.core.nav;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Points of interest by category: one pair of keys turns to the next category
 * with something in it, another steps through its points, nearest first from
 * where the player set out. Stepping moves the player, so the order is held
 * from that place until they walk off the points or turn to another category.
 * They can also be looked through from where the player stands, moving nobody.
 * Points are compared by equals and read fresh on every key.
 */
public final class PointCycle<P> {
    public interface Source<P> {
        /** Every category there can be, in order. */
        List<String> categories();

        List<P> points(String category);

        double distance(P a, P b);

        /** Whether the points of a category come in an order of their own, as a route does, not nearest first. */
        default boolean ordered(String category) {
            return false;
        }
    }

    private final Source<P> source;
    private String category;
    private P from;
    private P seen;
    private P seenFrom;

    public PointCycle(Source<P> source) {
        this.source = source;
    }

    /** The category in hand, or null before the first. */
    public String category() {
        return category;
    }

    /** Where the player set out from: what distances are measured from. */
    public P from() {
        return from;
    }

    /** How many points the category in hand has. */
    public int count() {
        return category == null ? 0 : points(category).size();
    }

    /** Take this category in hand, whatever it holds. */
    public void choose(String next) {
        category = next;
        from = null;
        seen = null;
    }

    /** To the next or previous category with something in it, round past the ends. False: there is none. */
    public boolean turn(int step) {
        List<String> all = source.categories();
        int at = all.indexOf(category);
        if (at < 0) {
            at = step > 0 ? -1 : all.size();
        }
        for (int i = 1; i <= all.size(); i++) {
            String next = all.get(Math.floorMod(at + step * i, all.size()));
            if (!points(next).isEmpty()) {
                choose(next);
                return true;
            }
        }
        return false;
    }

    /** The next or previous point from where the player is; the first category that has any when this has none. */
    public P step(int step, P here) {
        if (!any()) {
            return null;
        }
        if (from == null || !points(category).contains(here)) {
            from = here;
        }
        List<P> points = inOrder(from);
        int at = points.indexOf(here);
        if (at < 0) {
            return points.get(step > 0 ? 0 : points.size() - 1);
        }
        return points.get(Math.floorMod(at + step, points.size()));
    }

    /**
     * The next or previous point after the last one looked at, without going
     * there; from a new place it starts over at the nearest. Null when there
     * is none, or no other and nothing new to say of it.
     */
    public P look(int step, P here) {
        if (!any()) {
            return null;
        }
        List<P> points = inOrder(here);
        int at = here.equals(seenFrom) ? points.indexOf(seen) : -1;
        if (at >= 0 && points.size() == 1) {
            return null;
        }
        seen = points.get(at >= 0 ? Math.floorMod(at + step, points.size()) : step > 0 ? 0 : points.size() - 1);
        seenFrom = here;
        return seen;
    }

    /** The point last looked at, while it is still one; or null. */
    public P seen() {
        return seen != null && category != null && points(category).contains(seen) ? seen : null;
    }

    private boolean any() {
        if (count() > 0) {
            return true;
        }
        category = null;
        return turn(1);
    }

    private List<P> inOrder(final P origin) {
        List<P> points = points(category);
        if (source.ordered(category)) {
            return points;
        }
        Collections.sort(points, new Comparator<P>() {
            @Override
            public int compare(P a, P b) {
                return Double.compare(source.distance(origin, a), source.distance(origin, b));
            }
        });
        return points;
    }

    // Two things on one tile are one point.
    private List<P> points(String of) {
        return new ArrayList<P>(new LinkedHashSet<P>(source.points(of)));
    }
}
