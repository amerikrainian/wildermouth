package wm.core.nav;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Points of interest by category: one pair of keys turns to the next category
 * with something in it, another steps through its points, nearest first from
 * where the player set out, and a third narrows them to one kind, all the
 * barrels. Stepping moves the player, so the order is held from that place
 * until they go somewhere of their own accord.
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

        /** What a point of a category is called, for those alike to be a kind: "Barrel". It may be several things. */
        default List<String> kinds(String category, P point) {
            return Collections.emptyList();
        }

        /** Every name a point of a category goes by, for a keyword to find it. */
        default List<String> names(String category, P point) {
            return kinds(category, point);
        }
    }

    private final Source<P> source;
    private String category;
    private String kind; // null: all of the category
    private P from;
    private P last; // where a step took the player
    private P seen;
    private P seenFrom;

    public PointCycle(Source<P> source) {
        this.source = source;
    }

    /** The category in hand, or null before the first. */
    public String category() {
        return category;
    }

    /** The kind in hand, or null for all of the category. */
    public String kind() {
        return kind;
    }

    /** Where the player set out from: what distances are measured from. */
    public P from() {
        return from;
    }

    /** How many points the category in hand has. */
    public int count() {
        return category == null ? 0 : inHand().size();
    }

    /** Take this category in hand, whatever it holds, to be gone through from where the player is. */
    public void choose(String next) {
        category = next;
        kind = null;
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
                category = next;
                kind = null;
                seen = null;
                return true;
            }
        }
        return false;
    }

    /**
     * To the next or previous kind in the category, nearest first, with all of
     * it between the last and the first. False: it has but one kind, or none.
     */
    public boolean turnKind(int step, P here) {
        List<String> all = count() == 0 ? Collections.<String>emptyList() : kinds(origin(here));
        if (all.size() < 2) {
            return false;
        }
        int at = kind == null ? 0 : all.indexOf(kind) + 1;
        int to = Math.floorMod(at + step, all.size() + 1);
        kind = to == 0 ? null : all.get(to - 1);
        seen = null;
        return true;
    }

    /** Whether the category has kinds to turn through. */
    public boolean hasKinds(P here) {
        return count() > 0 && kinds(here).size() > 1;
    }

    private List<String> kinds(P origin) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (P point : sorted(points(category), origin)) {
            out.addAll(source.kinds(category, point));
        }
        return new ArrayList<String>(out);
    }

    // Held while the player is where a step took them.
    private P origin(P here) {
        if (from == null || !here.equals(last)) {
            from = here;
            last = here;
        }
        return from;
    }

    /** The next or previous point from where the player is; the first category that has any when this has none. */
    public P step(int step, P here) {
        if (!any()) {
            return null;
        }
        List<P> points = inOrder(origin(here));
        int at = points.indexOf(here);
        last = points.get(at >= 0 ? Math.floorMod(at + step, points.size()) : step > 0 ? 0 : points.size() - 1);
        return last;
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
        return seen != null && category != null && inHand().contains(seen) ? seen : null;
    }

    private boolean any() {
        if (count() > 0) {
            return true;
        }
        category = null;
        return turn(1);
    }

    private List<P> inOrder(P origin) {
        return sorted(inHand(), origin);
    }

    private List<P> sorted(List<P> points, final P origin) {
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

    // Those of the kind in hand; once the last of it has gone, all of the category.
    private List<P> inHand() {
        List<P> all = points(category);
        if (kind == null) {
            return all;
        }
        List<P> out = new ArrayList<P>();
        for (P point : all) {
            if (source.kinds(category, point).contains(kind)) {
                out.add(point);
            }
        }
        if (out.isEmpty()) {
            kind = null;
            return all;
        }
        return out;
    }

    // Two things on one tile are one point.
    private List<P> points(String of) {
        return new ArrayList<P>(new LinkedHashSet<P>(source.points(of)));
    }
}
