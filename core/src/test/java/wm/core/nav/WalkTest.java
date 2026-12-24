package wm.core.nav;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class WalkTest {
    private static Walk walk(int... xy) {
        Walk w = new Walk(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) {
            w.to(xy[i], xy[i + 1], xy[i] + " " + xy[i + 1]);
        }
        return w;
    }

    @Test
    void straightStretchesAreOneStopEach() {
        Walk w = walk(14, 6, 14, 7, 14, 8, 14, 9, 14, 10, 15, 10, 16, 10, 17, 10);
        assertEquals(Arrays.asList("14 10", "17 10"), w.turns());
        assertEquals("17 10", w.end());
        assertArrayEquals(new int[] {14, 6}, w.first());
    }

    @Test
    void aDiagonalIsStraightAndTurningBackIsNot() {
        assertEquals(Arrays.asList("4 4"), walk(1, 1, 2, 2, 3, 3, 4, 4).turns());
        assertEquals(Arrays.asList("2 10", "5 10"), walk(5, 10, 4, 10, 3, 10, 2, 10, 3, 10, 4, 10, 5, 10).turns());
        assertEquals(Arrays.asList("2 1", "3 2"), walk(1, 1, 2, 1, 3, 2).turns());
    }

    @Test
    void aLongStepGoesOnAsAShortOneDid() {
        assertEquals(Arrays.asList("6 1"), walk(1, 1, 2, 1, 6, 1).turns());
        assertFalse(new Walk(1, 1).started());
    }
}
