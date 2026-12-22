package wm.core.nav;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A cursor that looks over a branching road without travelling it: on along
 * the road, back the way it came, and between the branches of a fork. A stop
 * is a choice when the one before it leads to others too.
 */
public final class RoadCursor<N> {
    public interface Road<N> {
        /** What a stop leads to, in the order drawn. */
        List<N> ahead(N stop);

        List<N> behind(N stop);

        /** Whether the player has been there: the way back prefers such a stop. */
        boolean visited(N stop);
    }

    /** Where a move ended, and the stops run past on the way there, nearest first. */
    public static final class Walk<N> {
        public final List<N> passed = new ArrayList<N>();
        public final N at;
        public final boolean choice;

        Walk(List<N> passed, N at, boolean choice) {
            this.passed.addAll(passed);
            this.at = at;
            this.choice = choice;
        }
    }

    private final Road<N> road;
    private final Deque<N> came = new ArrayDeque<N>();
    private N at;

    public RoadCursor(Road<N> road) {
        this.road = road;
    }

    public N at() {
        return at;
    }

    /** Put the cursor on a stop, come to from another or, with null, from nowhere in particular. */
    public void put(N stop, N from) {
        came.clear();
        if (from != null && !from.equals(stop)) {
            came.push(from);
        }
        at = stop;
    }

    /** The branches of the fork the cursor stands on, itself among them. */
    public List<N> branches() {
        N before = before();
        List<N> all = before == null ? Collections.<N>emptyList() : road.ahead(before);
        return all.contains(at) ? all : Collections.singletonList(at);
    }

    public boolean choice() {
        return at != null && branches().size() > 1;
    }

    // Where it came from; else the way here the player took, or the first there is.
    private N before() {
        if (at == null || !came.isEmpty()) {
            return came.peek();
        }
        List<N> behind = road.behind(at);
        for (N stop : behind) {
            if (road.visited(stop)) {
                return stop;
            }
        }
        return behind.isEmpty() ? null : behind.get(0);
    }

    /** On to the first of what lies ahead; run: past every stop that is no choice. Null at the road's end. */
    public Walk<N> on(boolean run) {
        List<N> passed = new ArrayList<N>();
        if (!step()) {
            return null;
        }
        while (run && !choice() && !road.ahead(at).isEmpty()) {
            passed.add(at);
            step();
        }
        return new Walk<N>(passed, at, choice());
    }

    private boolean step() {
        List<N> ahead = at == null ? Collections.<N>emptyList() : road.ahead(at);
        if (ahead.isEmpty()) {
            return false;
        }
        came.push(at);
        at = ahead.get(0);
        return true;
    }

    /** Back the way it came; run: to the last choice. Null at the road's start. */
    public Walk<N> back(boolean run) {
        List<N> passed = new ArrayList<N>();
        if (!retreat()) {
            return null;
        }
        while (run && !choice() && before() != null) {
            passed.add(at);
            retreat();
        }
        return new Walk<N>(passed, at, choice());
    }

    private boolean retreat() {
        N before = before();
        if (before == null) {
            return false;
        }
        came.poll();
        at = before;
        return true;
    }

    /** To the next or previous branch of the fork; false past the last. */
    public boolean branch(int step) {
        List<N> all = branches();
        int to = all.indexOf(at) + step;
        if (at == null || to < 0 || to >= all.size()) {
            return false;
        }
        N before = before();
        put(all.get(to), before, new ArrayList<N>(came));
        return true;
    }

    // The way walked so far is kept: back from the other branch is back to the same fork.
    private void put(N stop, N before, List<N> way) {
        at = stop;
        if (way.isEmpty() && before != null) {
            came.push(before);
        }
    }

    /** Every stop that can still be come to from one, with how many stops on it lies at the nearest; itself left out. */
    public static <N> Map<N, Integer> reach(Road<N> road, N from) {
        Map<N, Integer> out = new LinkedHashMap<N, Integer>();
        Deque<N> next = new ArrayDeque<N>();
        out.put(from, 0);
        next.add(from);
        while (!next.isEmpty()) {
            N stop = next.poll();
            for (N on : road.ahead(stop)) {
                if (!out.containsKey(on)) {
                    out.put(on, out.get(stop) + 1);
                    next.add(on);
                }
            }
        }
        out.remove(from);
        return out;
    }

    public interface Kinds<N> {
        /** What a stop counts as; it may be several things. */
        Set<String> of(N stop);
    }

    /**
     * The fewest and the most stops of each kind that one way from a stop to
     * the road's end can hold, that stop counted too.
     */
    public static <N> Map<String, int[]> tally(Road<N> road, Kinds<N> kinds, N from) {
        Set<String> all = new LinkedHashSet<String>(kinds.of(from));
        for (N stop : reach(road, from).keySet()) {
            all.addAll(kinds.of(stop));
        }
        Map<String, int[]> out = new LinkedHashMap<String, int[]>();
        for (String kind : all) {
            out.put(kind, count(road, kinds, kind, from, new HashMap<N, int[]>()));
        }
        return out;
    }

    private static <N> int[] count(Road<N> road, Kinds<N> kinds, String kind, N stop, Map<N, int[]> known) {
        int[] done = known.get(stop);
        if (done != null) {
            return done;
        }
        int own = kinds.of(stop).contains(kind) ? 1 : 0;
        int[] range = null;
        for (N on : road.ahead(stop)) {
            int[] then = count(road, kinds, kind, on, known);
            range = range == null ? then.clone()
                    : new int[] {Math.min(range[0], then[0]), Math.max(range[1], then[1])};
        }
        int[] out = range == null ? new int[] {own, own} : new int[] {range[0] + own, range[1] + own};
        known.put(stop, out);
        return out;
    }
}
