package wm.core.nav;

import java.util.ArrayList;
import java.util.List;

/** The way a unit goes over a board, tile by tile, and what is worth saying of it. */
public final class Walk {
    private final List<int[]> tiles = new ArrayList<int[]>();
    private final List<String> names = new ArrayList<String>();

    /** From a tile, which is said nothing of. */
    public Walk(int x, int y) {
        tiles.add(new int[] {x, y});
        names.add(null);
    }

    /** name: how the tile is told. */
    public void to(int x, int y, String name) {
        tiles.add(new int[] {x, y});
        names.add(name);
    }

    public boolean started() {
        return tiles.size() > 1;
    }

    public int[] first() {
        return tiles.get(0);
    }

    public int[] last() {
        return tiles.get(tiles.size() - 1);
    }

    /** Where it stands now. */
    public String end() {
        return names.get(names.size() - 1);
    }

    /** The tile each straight stretch ends on, in order: where it turned, then where it stands. */
    public List<String> turns() {
        List<String> out = new ArrayList<String>();
        for (int i = 1; i < tiles.size(); i++) {
            if (i == tiles.size() - 1 || !straight(tiles.get(i - 1), tiles.get(i), tiles.get(i + 1))) {
                out.add(names.get(i));
            }
        }
        return out;
    }

    private static boolean straight(int[] a, int[] b, int[] c) {
        int ax = b[0] - a[0];
        int ay = b[1] - a[1];
        int bx = c[0] - b[0];
        int by = c[1] - b[1];
        return ax * by == ay * bx && ax * bx + ay * by > 0;
    }
}
