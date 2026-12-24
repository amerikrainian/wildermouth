package wm.core.nav;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import wm.core.loc.Loc;

/**
 * The points of a board or map, for the keys: the scanner turns through
 * categories, the kinds of one and the points of either, and each quick list
 * steps through all it holds, leaving the scanner where it was. A step goes to
 * the point or, with {@link #snap} off, says what it is and where. A category
 * or kind of one point goes straight to it.
 */
public abstract class Scanner<P> {
    private final PointCycle.Source<P> source;
    private final QuickLists lists;
    private final String place;
    private final GraphNavigator nav;
    private final PointCycle<P> points;
    private final PointCycle<P> listed;
    private PointCycle<P> heard;

    /** place: the quick lists' name for where these points are. */
    protected Scanner(final PointCycle.Source<P> source, final QuickLists lists, final String place,
            GraphNavigator nav) {
        this.source = source;
        this.lists = lists;
        this.place = place;
        this.nav = nav;
        this.points = new PointCycle<P>(source);
        this.heard = points;
        this.listed = new PointCycle<P>(new PointCycle.Source<P>() {
            @Override
            public List<String> categories() {
                return Collections.emptyList(); // an empty list gives way to no other
            }

            @Override
            public List<P> points(String id) {
                return held(lists.find(Integer.parseInt(id)));
            }

            @Override
            public double distance(P a, P b) {
                return source.distance(a, b);
            }
        });
    }

    protected abstract P here();

    protected abstract boolean snap();

    /** To a point, read as it is come to; from: where the player set out; ahead: said before it, or null. */
    protected abstract void go(P to, P from, String ahead);

    /** What a point is and where it lies from here. */
    protected abstract String afar(P here, P to);

    protected abstract String name(String category);

    /** A step has come to a point, whether by going there or by saying it. */
    protected void stepped(P to) {
    }

    // ---- the scanner ----

    public void category(int step) {
        if (points.turn(step)) {
            turned(name(points.category()), true);
        }
    }

    public void kind(int step) {
        if (points.turnKind(step, here())) {
            turned(points.kind() == null ? Loc.get("ui", "points.all") : points.kind(), false);
        }
    }

    public boolean hasKinds() {
        return points.hasKinds(here());
    }

    public void point(int step) {
        step(points, step, null);
    }

    /** Take a category in hand, saying nothing. */
    public void choose(String category) {
        points.choose(category);
    }

    // The one point there is says itself what kind it is, but not what category it is in.
    private void turned(String name, boolean say) {
        if (points.count() == 1) {
            step(points, 1, say ? name : null);
        } else {
            nav.say(Loc.get("ui", "points.category", "name", name, "n", points.count()));
        }
    }

    private void step(PointCycle<P> cycle, int step, String ahead) {
        P here = here();
        P to = snap() ? cycle.step(step, here) : cycle.look(step, here);
        if (to == null) {
            return;
        }
        heard = cycle;
        stepped(to);
        if (snap() && !to.equals(here)) {
            go(to, cycle.from(), ahead);
        } else if (!snap() || ahead != null || cycle == points && points.kind() != null && points.count() == 1) {
            String said = afar(here, to);
            nav.say(ahead == null ? said : ahead + ", " + said);
        }
    }

    /** To the point last said from afar. */
    public void goToSeen() {
        P to = heard.seen();
        if (to != null && !to.equals(here())) {
            go(to, null, null);
        }
    }

    // ---- the quick lists ----

    public void list(int id, int step) {
        String key = String.valueOf(id);
        if (!key.equals(listed.category())) {
            listed.choose(key);
        }
        step(listed, step, null);
    }

    /** Whether a list holds anything here now. */
    public boolean lists(int id) {
        return !held(lists.find(id)).isEmpty();
    }

    private List<P> held(QuickLists.Entry list) {
        Set<P> out = new LinkedHashSet<P>();
        if (list != null) {
            List<String> known = source.categories();
            for (String category : list.in(place)) {
                if (known.contains(category)) {
                    out.addAll(source.points(category));
                }
            }
            for (String category : list.words().isEmpty() ? Collections.<String>emptyList() : known) {
                for (P point : source.points(category)) {
                    for (String name : out.contains(point) ? Collections.<String>emptyList()
                            : source.names(category, point)) {
                        if (list.wants(name)) {
                            out.add(point);
                        }
                    }
                }
            }
        }
        return new ArrayList<P>(out);
    }
}
