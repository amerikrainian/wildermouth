package wm.core.nav;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongSupplier;

import wm.contracts.speech.SpeechPipeline;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenManagerTest {
    private final List<String> spoken = new ArrayList<String>();
    private long millis;
    private ScreenManager screens;
    private GraphNavigator nav;
    private final Page map = new Page("Map", 1);
    private final Page story = new Page("Story", 9);
    private final Page popup = new Page("Popup", 10);

    private static final class Page extends AccessScreen {
        String name;
        String text;
        Object follows;
        boolean beneath;
        final int layer;
        boolean active;
        boolean more;
        boolean second;
        Object occasion = "first";

        Page(String name, int layer) {
            this.name = name;
            this.text = name;
            this.layer = layer;
        }

        @Override
        public String key() {
            return "page" + layer;
        }

        @Override
        public boolean takesOver(AccessScreen from, Object was) {
            return follows != null && follows == was;
        }

        @Override
        public String screenName() {
            return name;
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public int layer() {
            return layer;
        }

        @Override
        public Object occasion() {
            return occasion;
        }

        @Override
        public boolean waitsBeneath() {
            return beneath;
        }

        @Override
        public boolean moreToCome() {
            return more;
        }

        @Override
        public void build(GraphBuilder b) {
            if (!active) {
                throw new IllegalStateException(name + " built after it had gone");
            }
            if (text == null) {
                return;
            }
            NodeVtable vt = new NodeVtable();
            vt.announcements = Arrays.asList(NodeAnnouncement.of(text + " line " + occasion));
            b.addItem(ControlId.structural(text), vt);
            if (second) {
                NodeVtable next = new NodeVtable();
                next.announcements = Arrays.asList(NodeAnnouncement.of(text + " second line"));
                b.addItem(ControlId.structural("second"), next);
            }
        }
    }

    @BeforeEach
    void aStoryOverTheMap() {
        SpeechPipeline pipeline = new SpeechPipeline();
        pipeline.setTap(new SpeechPipeline.Tap() {
            @Override
            public void spoken(String cleanText, boolean interrupt, String source) {
                spoken.add(cleanText);
            }
        });
        nav = new GraphNavigator(pipeline);
        screens = new ScreenManager(nav, pipeline);
        screens.setClock(new LongSupplier() {
            @Override
            public long getAsLong() {
                return millis * 1000000;
            }
        });
        map.beneath = true;
        screens.register(map);
        screens.register(story);
        screens.register(popup);
        map.active = true;
        story.active = true;
        screens.tick();
        spoken.clear();
        story.active = false; // the choice is made
        story.more = true;
    }

    @Test
    void theOutcomeFollowsTheChoiceWithNoWordOfTheMap() {
        screens.tick();
        assertTrue(screens.holding());
        assertTrue(screens.ownsKeyboard());
        millis = 300;
        screens.tick();
        story.active = true;
        story.occasion = "second";
        screens.tick();
        assertFalse(screens.holding());
        assertEquals(Arrays.asList("Story", "Story line second"), spoken);
    }

    @Test
    void theMapIsAnnouncedOnceNothingMoreIsComing() {
        screens.tick();
        story.more = false;
        screens.tick();
        assertEquals(Arrays.asList("Map", "Map line first"), spoken);
    }

    @Test
    void theMapIsAnnouncedWhenTheWaitIsLong() {
        screens.tick();
        millis = 1999;
        screens.tick();
        assertTrue(spoken.isEmpty());
        millis = 2000;
        screens.tick();
        screens.tick();
        assertFalse(screens.holding());
        assertEquals(Arrays.asList("Map", "Map line first"), spoken);
    }

    @Test
    void aPopupMovedUpTheStackIsTheSamePopup() {
        Page above = new Page("Popup", 11);
        screens.register(above);
        popup.active = true;
        popup.occasion = "loading";
        screens.tick();
        spoken.clear();
        // Another goes in beneath: the place it had reads that one now.
        above.active = true;
        above.occasion = "loading";
        above.follows = "loading";
        popup.name = "Cards";
        popup.text = "Cards";
        popup.occasion = "cards";
        screens.tick();
        screens.tick();
        assertTrue(spoken.isEmpty(), spoken.toString());
        // It closes, and the one beneath is heard whole.
        above.active = false;
        screens.tick();
        assertEquals(Arrays.asList("Cards", "Cards line cards"), spoken);
    }

    // Popup, two lines, the second in focus, with another opened over it.
    private Page coveredOnItsSecondLine() {
        Page above = new Page("Confirm", 11);
        screens.register(above);
        popup.second = true;
        popup.active = true;
        screens.tick();
        nav.onAction(wm.core.nav.NavAction.DOWN);
        above.active = true;
        screens.tick();
        spoken.clear();
        return above;
    }

    @Test
    void aPopupReplacedWhileCoveredOpensAtItsTop() {
        Page above = coveredOnItsSecondLine();
        popup.occasion = "next"; // the gear found is dealt with, and the next find takes its place
        above.active = false;
        screens.tick();
        assertEquals(Arrays.asList("Popup", "Popup line next"), spoken);
    }

    @Test
    void aPopupOnlyCoveredKeepsItsPlace() {
        Page above = coveredOnItsSecondLine();
        above.active = false;
        screens.tick();
        assertEquals(Arrays.asList("Popup", "Popup second line"), spoken);
    }

    @Test
    void aNameThatComesLateIsStillSaidFirst() {
        popup.active = true;
        popup.name = null;
        popup.text = null;
        screens.tick();
        assertTrue(spoken.isEmpty());
        popup.name = "Foe Cards";
        popup.text = "Rager";
        screens.tick();
        screens.tick();
        assertEquals(Arrays.asList("Foe Cards", "Rager line first"), spoken);
    }

    @Test
    void aPopupBeneathIsReadAtOnce() {
        Page lower = new Page("Gear", 8);
        screens.register(lower);
        lower.active = true;
        screens.tick();
        assertFalse(screens.holding());
        assertEquals(Arrays.asList("Gear", "Gear line first"), spoken);
    }

    @Test
    void aPopupAboveIsNotWaitedOn() {
        popup.active = true;
        screens.tick();
        assertEquals(Arrays.asList("Popup", "Popup line first"), spoken);
    }
}
