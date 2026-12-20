package wm.core.nav;

/**
 * Bearings rounded to the points of a compass, numbered clockwise from north.
 * The way back is always exactly the opposite point: a bearing and its reverse
 * are rounded as one, so a tie on a boundary cannot fall differently each way.
 */
public final class Compass {
    private static final String[] NAMES = {"n", "nne", "ne", "ene", "e", "ese", "se", "sse",
            "s", "ssw", "sw", "wsw", "w", "wnw", "nw", "nnw"};

    private Compass() {
    }

    /** The nearest of this many points (an even count) to the way (dx, dy), with y counted northwards. */
    public static int point(double dx, double dy, int points) {
        if (dx < 0 || dx == 0 && dy < 0) {
            return (point(-dx, -dy, points) + points / 2) % points;
        }
        return (int) Math.floor(clockwise(dx, dy) / (360.0 / points) + 0.5) % points;
    }

    /** Degrees clockwise from north, 0 up to 360. */
    public static double clockwise(double dx, double dy) {
        double angle = Math.toDegrees(Math.atan2(dx, dy));
        return angle < 0 ? angle + 360 : angle;
    }

    /** The point's short name, "ne" or "nne", for the string tables. */
    public static String name(int point, int points) {
        return NAMES[point * NAMES.length / points];
    }
}
