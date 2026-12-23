package wm.core.nav;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuickListsTest {
    private static final String DEFAULTS = "1 mission=heroes map=heroes;2 mission=enemies";

    @Test
    void nothingSavedIsTheDefaults() {
        QuickLists lists = new QuickLists(DEFAULTS);
        lists.load("");
        assertEquals(2, lists.all().size());
        assertTrue(lists.isDefault());
        assertEquals(Collections.singleton("heroes"), lists.find(1).in("map"));
        assertTrue(lists.find(2).in("map").isEmpty());
        assertTrue(lists.isDefault()); // looked at, not changed
    }

    @Test
    void listsComeBackAsTheyWereLeft() {
        QuickLists lists = new QuickLists(DEFAULTS);
        QuickLists.Entry mine = lists.add();
        lists.toggle(mine, "mission", "doors");
        lists.toggle(mine, "mission", "hazards");
        lists.toggle(mine, "mission", "doors");
        lists.remove(lists.find(1));
        assertFalse(lists.isDefault());

        QuickLists again = new QuickLists(DEFAULTS);
        again.load(lists.save());
        assertNull(again.find(1));
        assertEquals(Collections.singleton("hazards"), again.find(3).in("mission"));
        again.reset();
        assertTrue(again.isDefault());
    }

    @Test
    void aNumberIsNeverUsedAgain() {
        QuickLists lists = new QuickLists(DEFAULTS);
        lists.remove(lists.add());
        QuickLists again = new QuickLists(DEFAULTS);
        again.load(lists.save());
        assertEquals(4, again.add().id);
    }

    @Test
    void withEveryListDeletedThereAreNone() {
        QuickLists lists = new QuickLists(DEFAULTS);
        lists.remove(lists.find(1));
        lists.remove(lists.find(2));
        QuickLists again = new QuickLists(DEFAULTS);
        again.load(lists.save());
        assertTrue(again.all().isEmpty());
    }

    @Test
    void namesAndKeywordsComeBackWhateverIsTyped() {
        QuickLists lists = new QuickLists(DEFAULTS);
        QuickLists.Entry mine = lists.add();
        lists.rename(mine, " A; b=c, d+e % \u00e9 ");
        assertTrue(lists.addWord(mine, "stone lamp, lit"));
        assertTrue(lists.addWord(mine, " Barrel "));
        assertFalse(lists.addWord(mine, "barrel"));
        assertFalse(lists.addWord(mine, "  "));

        QuickLists again = new QuickLists(DEFAULTS);
        again.load(lists.save());
        QuickLists.Entry back = again.find(mine.id);
        assertEquals("A; b=c, d+e % \u00e9", back.name());
        assertEquals(java.util.Arrays.asList("stone lamp, lit", "Barrel"), back.words());
        assertTrue(back.wants("Old Barrel"));
        assertFalse(back.wants("Lamp"));
        again.removeWord(back, "Barrel");
        assertFalse(back.wants("Old Barrel"));
    }
}
