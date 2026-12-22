package wm.core.nav;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// start -> a -> b -> (camp | chest | gold); camp -> boss1; chest, gold -> mid -> boss1; boss1 -> end
class RoadCursorTest {
    private final Map<String, List<String>> ways = new HashMap<String, List<String>>();
    private final Set<String> visited = new HashSet<String>();
    private RoadCursor<String> cursor;
    private final RoadCursor.Road<String> road = new RoadCursor.Road<String>() {
        @Override
        public List<String> ahead(String stop) {
            List<String> on = ways.get(stop);
            return on == null ? Collections.<String>emptyList() : on;
        }

        @Override
        public List<String> behind(String stop) {
            List<String> out = new ArrayList<String>();
            for (String from : Arrays.asList("start", "a", "b", "camp", "chest", "gold", "mid", "boss")) {
                if (ahead(from).contains(stop)) {
                    out.add(from);
                }
            }
            return out;
        }

        @Override
        public boolean visited(String stop) {
            return visited.contains(stop);
        }
    };

    @BeforeEach
    void lay() {
        ways.put("start", Arrays.asList("a"));
        ways.put("a", Arrays.asList("b"));
        ways.put("b", Arrays.asList("camp", "chest", "gold"));
        ways.put("camp", Arrays.asList("boss"));
        ways.put("chest", Arrays.asList("mid"));
        ways.put("gold", Arrays.asList("mid"));
        ways.put("mid", Arrays.asList("boss"));
        cursor = new RoadCursor<String>(road);
        cursor.put("start", null);
    }

    @Test
    void goesOnAStopAtATimeAndKnowsAFork() {
        assertFalse(cursor.on(false).choice);
        assertEquals("b", cursor.on(false).at);
        RoadCursor.Walk<String> fork = cursor.on(false);
        assertEquals("camp", fork.at);
        assertTrue(fork.choice);
    }

    @Test
    void runsOnToTheNextChoiceTellingWhatItPassed() {
        RoadCursor.Walk<String> walk = cursor.on(true);
        assertEquals(Arrays.asList("a", "b"), walk.passed);
        assertEquals("camp", walk.at);
        assertTrue(walk.choice);
    }

    @Test
    void runsToTheEndWhereNoChoiceIsLeft() {
        cursor.put("chest", "b");
        RoadCursor.Walk<String> walk = cursor.on(true);
        assertEquals(Arrays.asList("mid"), walk.passed);
        assertEquals("boss", walk.at);
        assertFalse(walk.choice);
        assertNull(cursor.on(true));
    }

    @Test
    void branchesStopAtTheEdges() {
        cursor.on(true);
        assertFalse(cursor.branch(-1));
        assertTrue(cursor.branch(1));
        assertTrue(cursor.branch(1));
        assertEquals("gold", cursor.at());
        assertFalse(cursor.branch(1));
    }

    @Test
    void goesBackTheWayItCameWhereRoadsMeet() {
        cursor.on(true);
        cursor.branch(1);
        cursor.branch(1);
        cursor.on(false);
        assertEquals("mid", cursor.at());
        assertEquals("gold", cursor.back(false).at); // not chest, the first that leads there
        RoadCursor.Walk<String> walk = cursor.back(false);
        assertEquals("b", walk.at);
        assertFalse(walk.choice);
    }

    @Test
    void runsBackToTheLastChoice() {
        cursor.on(true);
        cursor.branch(1);
        cursor.on(true);
        RoadCursor.Walk<String> walk = cursor.back(true);
        assertEquals(Arrays.asList("mid"), walk.passed);
        assertEquals("chest", walk.at);
        assertTrue(walk.choice);
    }

    @Test
    void fromAStopJumpedToTheWayBackIsTheOneTravelled() {
        visited.add("gold");
        cursor.put("mid", null);
        assertEquals("gold", cursor.back(false).at);
        cursor.put("start", null);
        assertNull(cursor.back(false));
    }

    @Test
    void reachesWhatLiesAheadAtTheNearest() {
        Map<String, Integer> reach = RoadCursor.reach(road, "b");
        assertEquals(Integer.valueOf(1), reach.get("chest"));
        assertEquals(Integer.valueOf(2), reach.get("boss"));
        assertFalse(reach.containsKey("a"));
        assertFalse(RoadCursor.reach(road, "camp").containsKey("mid"));
    }

    @Test
    void talliesTheFewestAndTheMostOfEachKindOnAnyWay() {
        RoadCursor.Kinds<String> kinds = new RoadCursor.Kinds<String>() {
            @Override
            public Set<String> of(String stop) {
                return "camp".equals(stop) ? Collections.singleton("camp")
                        : "mid".equals(stop) || "chest".equals(stop) || "b".equals(stop) ? Collections.singleton("fight")
                                : "boss".equals(stop) ? Collections.singleton("boss") : Collections.<String>emptySet();
            }
        };
        Map<String, int[]> tally = RoadCursor.tally(road, kinds, "b");
        assertArrayEquals(new int[] {1, 3}, tally.get("fight"));
        assertArrayEquals(new int[] {0, 1}, tally.get("camp"));
        assertArrayEquals(new int[] {1, 1}, tally.get("boss"));
    }
}
