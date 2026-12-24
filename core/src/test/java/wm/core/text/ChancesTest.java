package wm.core.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class ChancesTest {
    @Test
    void theChanceSaidIsThatOfWhatItDoes() {
        Chances c = new Chances();
        c.add(0.87f, 10, "6 damage");
        c.add(0.87f, 5, "2 armor shredded");
        assertEquals(Arrays.asList("87%", "6 damage", "2 armor shredded"), c.told(true));
    }

    @Test
    void thingsLessLikelyHaveTheirOwn() {
        Chances c = new Chances();
        c.add(0.42f, 1, "gains Pinned");
        c.add(0.9f, 10, "4 damage");
        assertEquals(Arrays.asList("90%", "4 damage", "42%", "gains Pinned"), c.told(true));
    }

    @Test
    void whatIsCertainIsSaidAsSuchOnlyOfAnAttack() {
        Chances c = new Chances();
        c.add(1f, 10, "2 damage");
        assertEquals(Arrays.asList("2 damage"), c.told(false));
        assertEquals(Arrays.asList("100%", "2 damage"), c.told(true));
        c.add(0f, 1, "never");
        c.add(1f, 1, null);
        assertEquals(Arrays.asList("2 damage"), c.told(false));
        assertTrue(new Chances().isEmpty());
    }
}
