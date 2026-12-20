package wm.module.screens;

/**
 * A screen with points of interest: [ and ] turn through their categories,
 * comma and period through the points, going to each or, with auto-snap off,
 * staying and saying where it lies.
 */
public interface PointsScreen {
    void category(int step);

    void point(int step);

    /** To the point last said from afar. */
    void goToSeen();
}
