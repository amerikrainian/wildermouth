package wm.core.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VolumeSettingTest {
    private final CategorySetting root = new CategorySetting("root", () -> "Settings");
    private final VolumeSetting master = root.add(new VolumeSetting("master", () -> "Master", null));
    private final VolumeSetting wall = root.add(new VolumeSetting("wall", () -> "Wall", master));
    private final Settings settings = new Settings(root);

    @Test
    void theMasterMovesTheRestAndKeepsThemApart() {
        assertTrue(wall.adjust(3));
        assertEquals(130, wall.get());
        assertTrue(master.adjust(-5));
        assertEquals(50, master.get());
        assertEquals(80, wall.get());
        assertEquals("30", settings.snapshot().get("wall"));
    }

    @Test
    void theyStopAtSilenceAndAtTwiceTheLevel() {
        assertTrue(wall.adjust(50));
        assertEquals(200, wall.get());
        assertFalse(wall.adjust(1));
        master.adjust(-10);
        assertEquals(100, wall.get());
        assertTrue(wall.adjust(-50));
        assertEquals(0, wall.get());
        assertFalse(wall.adjust(-1));
        master.adjust(10);
        assertEquals(100, wall.get()); // as far above the master as it was set
    }

    @Test
    void oneHeldAtTheTopComesBackWhereItWas() {
        wall.adjust(5);
        master.adjust(10);
        assertEquals(200, wall.get());
        master.adjust(-10);
        assertEquals(150, wall.get());
    }
}
