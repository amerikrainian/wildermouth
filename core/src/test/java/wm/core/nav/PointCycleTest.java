package wm.core.nav;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Points on a line, by their number.
class PointCycleTest {
    private final Map<String, List<Integer>> points = new HashMap<String, List<Integer>>();
    private final PointCycle<Integer> cycle = new PointCycle<Integer>(new PointCycle.Source<Integer>() {
        @Override
        public List<String> categories() {
            return Arrays.asList("targets", "foes", "doors", "route", "props");
        }

        @Override
        public List<Integer> points(String category) {
            return points.containsKey(category) ? points.get(category) : new ArrayList<Integer>();
        }

        @Override
        public double distance(Integer a, Integer b) {
            return Math.abs(a - b);
        }

        @Override
        public boolean ordered(String category) {
            return category.equals("route");
        }

        @Override
        public List<String> kinds(String category, Integer point) {
            return category.equals("props") ? Arrays.asList(point % 2 == 0 ? "barrel" : "lamp") : Arrays.asList("foe");
        }
    });

    @Test
    void categoriesWithNothingInThemArePassedOver() {
        points.put("foes", Arrays.asList(1, 2, 2));
        points.put("doors", Arrays.asList(9));
        assertTrue(cycle.turn(1));
        assertEquals("foes", cycle.category());
        assertEquals(2, cycle.count()); // one tile, two things
        cycle.turn(1);
        assertEquals("doors", cycle.category());
        cycle.turn(1);
        assertEquals("foes", cycle.category());
        cycle.turn(-1);
        assertEquals("doors", cycle.category());
    }

    @Test
    void aRouteIsSteppedThroughInItsOwnOrder() {
        points.put("route", Arrays.asList(8, 3, 5));
        cycle.turn(1);
        assertEquals(8, cycle.step(1, 4));
        assertEquals(3, cycle.step(1, 8));
        assertEquals(5, cycle.step(1, 3));
        assertEquals(8, cycle.look(1, 4));
        assertEquals(3, cycle.look(1, 4));
    }

    @Test
    void theFirstTurnBackIsTheLastCategory() {
        points.put("foes", Arrays.asList(1));
        points.put("doors", Arrays.asList(9));
        cycle.turn(-1);
        assertEquals("doors", cycle.category());
    }

    @Test
    void nothingAnywhereIsNothing() {
        assertFalse(cycle.turn(1));
        assertNull(cycle.step(1, 0));
    }

    @Test
    void pointsGoNearestFirstFromWhereThePlayerSetOut() {
        points.put("foes", Arrays.asList(20, 8, 13));
        assertEquals(8, cycle.step(1, 10));
        assertEquals(13, cycle.step(1, 8));
        assertEquals(20, cycle.step(1, 13)); // not back to 8, though that is as near to 13
        assertEquals(8, cycle.step(1, 20));
        assertEquals(20, cycle.step(-1, 8));
        assertEquals(10, cycle.from());
    }

    @Test
    void walkingOffThePointsSetsOutAnew() {
        points.put("foes", Arrays.asList(8, 13, 20));
        cycle.step(1, 10);
        assertEquals(20, cycle.step(1, 18));
        assertEquals(18, cycle.from());
    }

    @Test
    void lookingGoesThroughThemFromWhereThePlayerStands() {
        points.put("foes", Arrays.asList(20, 8, 13));
        assertNull(cycle.seen());
        assertEquals(8, cycle.look(1, 10));
        assertEquals(13, cycle.look(1, 10));
        assertEquals(13, cycle.seen());
        assertEquals(20, cycle.look(1, 10));
        assertEquals(8, cycle.look(1, 10));
        assertEquals(20, cycle.look(1, 19)); // moved: the nearest again
        points.put("foes", Arrays.asList(8));
        assertNull(cycle.seen()); // it has gone
    }

    @Test
    void theOnlyPointIsSaidAgainOnlyFromElsewhere() {
        points.put("doors", Arrays.asList(9));
        assertEquals(9, cycle.look(1, 3));
        assertNull(cycle.look(1, 3));
        assertEquals(9, cycle.look(1, 4));
        cycle.turn(1);
        assertNull(cycle.seen());
        assertEquals(9, cycle.look(-1, 4));
    }

    @Test
    void anEmptiedCategoryGivesWayToTheFirstWithAny() {
        points.put("targets", Arrays.asList(3));
        points.put("foes", Arrays.asList(5));
        cycle.choose("targets");
        assertEquals(3, cycle.step(1, 0));
        points.remove("targets");
        assertEquals(5, cycle.step(1, 3));
        assertEquals("foes", cycle.category());
    }

    @Test
    void aCategoryNarrowsToEachKindNearestFirstAndBackToAll() {
        points.put("props", Arrays.asList(1, 4, 6, 20));
        cycle.turn(1);
        assertTrue(cycle.hasKinds(5));
        assertEquals(4, cycle.count());
        assertTrue(cycle.turnKind(1, 5));
        assertEquals("barrel", cycle.kind());
        assertEquals(3, cycle.count());
        assertEquals(4, cycle.step(1, 5));
        assertEquals(6, cycle.step(1, 4));
        cycle.turnKind(1, 6);
        assertEquals("lamp", cycle.kind());
        assertEquals(1, cycle.step(1, 6));
        assertEquals(5, cycle.from()); // still from where they set out
        cycle.turnKind(1, 1);
        assertNull(cycle.kind());
        cycle.turnKind(-1, 1);
        assertEquals("lamp", cycle.kind());
    }

    @Test
    void oneKindIsNothingToTurnThrough() {
        points.put("foes", Arrays.asList(1, 2));
        cycle.turn(1);
        assertFalse(cycle.turnKind(1, 0));
        assertFalse(cycle.hasKinds(0));
    }

    @Test
    void theLastOfAKindGoneItIsAllAgain() {
        points.put("props", Arrays.asList(1, 4));
        cycle.turn(1);
        cycle.turnKind(1, 5);
        points.put("props", Arrays.asList(1, 3));
        assertEquals(2, cycle.count());
        assertNull(cycle.kind());
    }

    @Test
    void turningTheCategoryKeepsWhereThePlayerSetOut() {
        points.put("foes", Arrays.asList(8));
        points.put("doors", Arrays.asList(2, 12));
        cycle.turn(1);
        assertEquals(8, cycle.step(1, 5));
        cycle.turn(1);
        assertEquals(2, cycle.step(1, 8)); // nearer to 5, not to 8
    }
}
