package wm.core.comics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CaptionTest {
    /** The game's own fields, by name. */
    public static class Panel {
        public String bg = "cave.jpg";
        public Object bgAuto;
        public boolean bgNighttime;
        public List<Slot> actorSlots = new ArrayList<>();
        public String resolvedBg;
    }

    public static class Slot {
        public Object role = "leader";
        public int roleIndex;
        public String assetSpec;
        public String form = "frame-default";
        public Object facing;
        public Object focus;
        public float size = 0.527f;
        public Float drawDepth;
        public boolean preTransformation;
        public Point anchor = new Point();
        public Object head;
        public Object neck;
        public Object foot;
        public Object entityId;
        public String overrideForm;
        public String overrideNameTag;
    }

    public static class Point {
        public float x = 0.245f;
        public float y = 0.367f;
    }

    private static Panel panel() {
        Panel p = new Panel();
        p.actorSlots.add(new Slot());
        return p;
    }

    @Test
    void sameDrawingSameKey() throws Exception {
        assertEquals(PanelKey.of(panel()), PanelKey.of(panel()));
        assertEquals(16, PanelKey.of(panel()).length());
    }

    @Test
    void whatTheGameWritesInDoesNotCount() throws Exception {
        Panel told = panel();
        told.resolvedBg = "cave.jpg";
        told.actorSlots.get(0).entityId = "someone";
        told.actorSlots.get(0).overrideForm = "frame-sad";
        told.actorSlots.get(0).overrideNameTag = "translated";
        assertEquals(PanelKey.of(panel()), PanelKey.of(told));
    }

    @Test
    void anotherDrawingAnotherKey() throws Exception {
        Panel moved = panel();
        moved.actorSlots.get(0).anchor.x = 0.3f;
        Panel sad = panel();
        sad.actorSlots.get(0).form = "frame-sad";
        assertNotEquals(PanelKey.of(panel()), PanelKey.of(moved));
        assertNotEquals(PanelKey.of(panel()), PanelKey.of(sad));
    }

    @Test
    void changedGameIsNotSilent() {
        assertThrows(NoSuchFieldException.class, () -> PanelKey.of(new Object()));
    }

    @Test
    void heroesAreNamed() {
        Map<String, String> cast = new HashMap<>();
        cast.put("leader", "Ana $1");
        cast.put("party.1", "Bram");
        assertEquals("Ana $1's hand is on Bram.", Caption.fill("{leader}'s hand is on {party.1}.", cast::get));
        assertEquals("Rain.", Caption.fill("Rain.", cast::get));
        cast.put("leader:face", "grim");
        assertEquals("Ana $1 looks grim.", Caption.fill("{leader} looks {leader:face}.", cast::get));
        assertNull(Caption.fill("{leader} looks at {healer}.", cast::get));
        assertNull(Caption.fill(null, cast::get));
    }

    @Test
    void theAbsentAreLeftOut() {
        Map<String, String> cast = new HashMap<>();
        cast.put("a", "Ana");
        cast.put("b", "Bram");
        cast.put("c", "Cy");
        assertEquals("Ana, Bram and Cy wait.", Caption.fill("{a}, {b} and {c} wait.", cast::get));
        assertEquals("Ana, Bram and Cy wait.", Caption.fill("{a}, {x}, {b} and {c} wait.", cast::get));
        assertEquals("Ana and Bram wait.", Caption.fill("{a}, {b} and {x} wait.", cast::get));
        assertEquals("Ana and Bram wait.", Caption.fill("{a}, {b}, and {x} wait.", cast::get));
        assertNull(Caption.fill("{a}, {x} and {y} wait.", cast::get));
        assertNull(Caption.fill("{a} and {x} wait.", cast::get));
    }

    @Test
    void aLaterSentenceAboutTheAbsentIsLeftOut() {
        Map<String, String> cast = new HashMap<>();
        cast.put("a", "Ana");
        assertEquals("Ana waits. Rain falls.", Caption.fill("{a} waits. {x} scowls. Rain falls.", cast::get));
        assertNull(Caption.fill("{x} scowls. {a} waits.", cast::get));
    }
}
