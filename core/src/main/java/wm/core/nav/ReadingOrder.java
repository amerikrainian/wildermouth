package wm.core.nav;

import java.util.ArrayList;
import java.util.List;

/**
 * The order to read boxes of words laid out over a picture, given in the order
 * their author listed them. One clearly higher is read first; those about
 * level keep the author's order, which knows better than left and right who
 * answers whom.
 */
public final class ReadingOrder {
    private ReadingOrder() {
    }

    /**
     * The boxes' indices in reading order.
     *
     * @param heights where the top of each box is, counted upwards
     * @param level   how much higher one must be to count as clearly higher
     */
    public static List<Integer> of(float[] heights, float level) {
        List<Integer> left = new ArrayList<Integer>();
        for (int i = 0; i < heights.length; i++) {
            left.add(i);
        }
        List<Integer> out = new ArrayList<Integer>();
        while (!left.isEmpty()) {
            float highest = Float.NEGATIVE_INFINITY;
            for (int i : left) {
                highest = Math.max(highest, heights[i]);
            }
            for (int at = 0; at < left.size(); at++) {
                if (heights[left.get(at)] >= highest - level) {
                    out.add(left.remove(at)); // the first listed with nothing clearly above it
                    break;
                }
            }
        }
        return out;
    }
}
