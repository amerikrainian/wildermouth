package wm.module.screens;

import wm.core.nav.Scanner;

/**
 * A screen with points of interest: keys turn through their categories and
 * step through the points, going to each or, with auto-snap off, staying and
 * saying where it lies.
 */
public interface PointsScreen {
    void category(int step);

    void point(int step);

    /** The points' kinds and the quick lists; null where there are none. */
    Scanner<?> scanner();
}
