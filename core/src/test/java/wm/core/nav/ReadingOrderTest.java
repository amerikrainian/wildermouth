package wm.core.nav;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReadingOrderTest {
    @Test
    void theHigherIsReadFirstWhateverTheListSays() {
        assertEquals(Arrays.asList(1, 0), ReadingOrder.of(new float[] {80, 250}, 26));
        assertEquals(Arrays.asList(2, 0, 1), ReadingOrder.of(new float[] {150, 60, 250}, 26));
    }

    @Test
    void boxesAboutLevelKeepTheirOrder() {
        assertEquals(Arrays.asList(0, 1), ReadingOrder.of(new float[] {240, 250}, 26));
        assertEquals(Arrays.asList(0, 1, 2), ReadingOrder.of(new float[] {250, 250, 250}, 26));
    }

    @Test
    void aStaircaseOfSmallStepsStillEnds() {
        // Each is about level with the next, the first and last are not.
        assertEquals(Arrays.asList(1, 2, 0), ReadingOrder.of(new float[] {200, 220, 240}, 26));
    }

    @Test
    void noBoxesAreNoOrder() {
        assertEquals(Collections.<Integer>emptyList(), ReadingOrder.of(new float[0], 26));
    }
}
