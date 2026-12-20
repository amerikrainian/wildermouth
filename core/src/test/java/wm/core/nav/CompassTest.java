package wm.core.nav;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompassTest {
    private static String eighth(double dx, double dy) {
        return Compass.name(Compass.point(dx, dy, 8), 8);
    }

    @Test
    void theEightWaysRunClockwiseFromNorth() {
        int[][] ways = {{0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}};
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        for (int i = 0; i < ways.length; i++) {
            assertEquals(i, Compass.point(ways[i][0], ways[i][1], 8));
            assertEquals(names[i], eighth(ways[i][0], ways[i][1]));
        }
    }

    @Test
    void aBearingJustWestOfNorthIsNorth() {
        assertEquals("n", eighth(-0.1, 1));
        assertEquals("nnw", Compass.name(Compass.point(-0.4, 1, 16), 16));
    }

    @Test
    void theWayBackIsTheOppositePointAtEveryAngle() {
        for (int points : new int[] {8, 16}) {
            for (int i = 0; i < 3600 * 4; i++) {
                double a = Math.toRadians(i / 40.0); // boundaries of both included
                double dx = Math.sin(a) * 7;
                double dy = Math.cos(a) * 7;
                assertEquals((Compass.point(dx, dy, points) + points / 2) % points, Compass.point(-dx, -dy, points),
                        points + " points at " + i / 40.0);
            }
        }
    }
}
