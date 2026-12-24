package wm.core.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import wm.contracts.speech.SpeechPipeline;
import wm.core.buffers.EventLog;
import wm.core.buffers.NodeLines;
import wm.core.graph.ControlId;
import wm.core.graph.GraphAnnouncer;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphNode;
import wm.core.graph.KeyGraph;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;

/** What the player sets of one kind of thing: spoken, in the control buffer, worded, and whose events are heard. */
class ConfiguredSpeechTest {
    private final Announcements a = new Announcements(new CategorySetting("root", () -> "Settings"));
    private final Settings settings;
    private final Map<String, String> foe = new LinkedHashMap<String, String>();
    private final Map<String, List<String>> tip = new LinkedHashMap<String, List<String>>();

    ConfiguredSpeechTest() {
        a.runsOn("size");
        a.choice("health", "wording", Arrays.asList(new ChoiceSetting.Option("full", () -> "Full"),
                new ChoiceSetting.Option("number", () -> "Number")));
        List<String> parts = Arrays.asList("label", "size", "health", "cover");
        a.readout(Announcements.TILES, "enemy", parts);
        a.readout(Announcements.TILES, "hero", parts);
        a.off("tiles.enemy", "cover");
        a.buffer("enemy", Arrays.asList("label", "size", "health", "abilities", "cover"), "cover");
        CategorySetting top = a.page("tiles.enemy");
        while (top.parent() != null) {
            top = top.parent();
        }
        settings = new Settings(top);
        GraphAnnouncer.partPolicy = a;
        NodeLines.policy = a;
        foe.put("label", "Gorgon");
        foe.put("size", "2x2");
        foe.put("health", "12/12 Health");
        foe.put("cover", "good cover");
        tip.put("abilities", Arrays.asList("Gorgon", "Claw, 4 damage"));
    }

    @AfterEach
    void clear() {
        GraphAnnouncer.partPolicy = null;
        NodeLines.policy = null;
    }

    private void set(String path, boolean on) {
        ((BoolSetting) settings.find(path)).set(on);
    }

    private NodeVtable foe() {
        NodeVtable vt = new NodeVtable();
        vt.readout = "tiles.enemy";
        vt.buffer = "enemy";
        vt.sections = () -> tip;
        vt.announcements = new ArrayList<NodeAnnouncement>();
        for (String part : foe.keySet()) {
            NodeAnnouncement n = new NodeAnnouncement(() -> foe.get(part), true, part);
            n.liveGroup = "tile";
            vt.announcements.add(n);
        }
        return vt;
    }

    private static final ControlId TILE = ControlId.structural("tile");

    private GraphNode node() {
        GraphNode n = new GraphNode();
        n.id = TILE;
        n.vtable = foe();
        return n;
    }

    @Test
    void aKindOfThingHasItsOwnPartsOffAndOn() {
        assertEquals("Gorgon 2x2, 12/12 Health", GraphAnnouncer.leafText(node()));
        set("announcements.health.enabled", false);
        assertEquals("Gorgon 2x2", GraphAnnouncer.leafText(node()));
        Map<String, String> ann = new LinkedHashMap<String, String>();
        ann.put("label", "Ann");
        ann.put("health", "5/5 Health");
        ann.put("cover", "good cover");
        assertEquals("Ann, good cover", a.compose("tiles.hero", ann)); // silenced for heroes too, who say cover
        set("tiles.enemy.health.enabled", true);
        set("tiles.enemy.cover.enabled", true);
        assertEquals("Gorgon 2x2, 12/12 Health, good cover", GraphAnnouncer.leafText(node()));
        ((BoolSetting) settings.find("tiles.enemy.cover.enabled")).toggle();
        assertTrue(((BoolSetting) settings.find("tiles.enemy.cover.enabled")).inherits()); // off, as it came
    }

    @Test
    void theBufferKeepsWhatIsSilencedAndHasItsOwnOrder() {
        set("tiles.enemy.health.enabled", false);
        assertEquals(Arrays.asList("Gorgon 2x2, 12/12 Health", "Claw, 4 damage"), NodeLines.lines(node()));
        set("buffers.enemy.health.enabled", false);
        a.page("buffers.enemy").partOrder.move("abilities", -1);
        a.page("buffers.enemy").partOrder.move("abilities", -1);
        assertEquals(Arrays.asList("Gorgon", "Claw, 4 damage", "2x2"), NodeLines.lines(node()));
    }

    @Test
    void aPageIsPutBackInOneWrite() {
        set("tiles.enemy.health.enabled", false);
        set("tiles.enemy.cover.enabled", true);
        List<Map<String, String>> written = new ArrayList<Map<String, String>>();
        settings.setWriter(written::add);
        a.page("tiles.enemy").reset();
        assertEquals(1, written.size());
        assertTrue(written.get(0).isEmpty());
        set("tiles.enemy.health.enabled", false);
        assertEquals(2, written.size());
    }

    @Test
    void aWordingIsSetForAllAndForOne() {
        ChoiceSetting all = (ChoiceSetting) settings.find("announcements.health.wording");
        ChoiceSetting foes = (ChoiceSetting) settings.find("tiles.enemy.health.wording");
        all.set("number");
        assertEquals("number", a.chosen("tiles.enemy", "health"));
        assertEquals("full", a.chosen("buffers.enemy", "health"));
        foes.set("full");
        assertTrue(foes.custom());
        assertEquals("full", a.chosen("tiles.enemy", "health"));
        assertEquals("number", a.chosen("tiles.hero", "health"));
        foes.set("number");
        assertFalse(foes.custom());
        assertNull(a.chosen("tiles.enemy", "label"));
    }

    @Test
    void anEventIsHeardOfTheSidesThePlayerAsksFor() {
        CategorySetting root = new CategorySetting("root", () -> "Settings");
        Announcements events = new Announcements(root);
        events.event("damage", Collections.<String>emptyList(), Arrays.asList("yours", "enemies"));
        Settings all = new Settings(root);
        EventLog log = new EventLog(new SpeechPipeline(), events);
        ((BoolSetting) all.find("events.damage.of_enemies")).set(false);
        log.say("damage", "enemies", "Rager took 2", false);
        log.say("damage", "yours", "Ann took 1", false);
        log.say("damage", null, "The roof fell", false);
        assertEquals(Arrays.asList("Ann took 1", "The roof fell"), log.lines());
    }

    @Test
    void aNameIsLeftOutOnlyRightAfterALineOfTheSameOne() {
        CategorySetting root = new CategorySetting("root", () -> "Settings");
        Announcements events = new Announcements(root);
        for (String key : new String[] {"move", "ability", "damage"}) {
            events.event(key, Collections.<String>emptyList(), Arrays.asList("enemies"));
        }
        events.event("turn", Collections.<String>emptyList());
        Settings all = new Settings(root);
        List<String> spoken = new ArrayList<String>();
        SpeechPipeline speech = new SpeechPipeline();
        speech.setTap((text, interrupt, source) -> spoken.add(text));
        EventLog log = new EventLog(speech, events);
        long[] others = {0};
        log.setOthers(() -> others[0]);
        List<String> roe = Arrays.asList("Roe", "Roe the Swift");
        log.say("move", "enemies", 1, roe, "Roe moves to 5 5", false);
        log.say("ability", "enemies", 1, roe, "Roe used Antlers.", false);
        log.say("ability", "enemies", 2, roe, "Roe used Antlers.", false); // another roe
        log.say("damage", "enemies", 2, roe, "Roe the Swift took 1 shred.", false);
        others[0]++; // the player looked elsewhere
        log.say("damage", "enemies", 2, roe, "Roe took 1 damage.", false);
        log.say("damage", "enemies", 2, roe, "Roe: Stunt (+3)", false);
        log.say("turn", null, "It is now your turn.", false);
        log.say("damage", "enemies", 2, roe, "Roe took 2 damage.", false);
        log.say("damage", "enemies", 2, roe, "The roe died.", false); // begins with no name of its
        assertEquals(Arrays.asList("Roe moves to 5 5", "Used Antlers.", "Roe used Antlers.", "Took 1 shred.",
                "Roe took 1 damage.", "Stunt (+3)", "It is now your turn.", "Roe took 2 damage.", "The roe died."), spoken);
        assertTrue(log.lines().contains("Roe the Swift took 1 shred."));

        spoken.clear();
        ((ChoiceSetting) all.find("events.damage.names")).set("always");
        log.say("damage", "enemies", 2, roe, "Roe took 3 damage.", false);
        log.say("move", "enemies", 2, roe, "Roe moves to 6 6", false);
        ((ChoiceSetting) all.find("events.names")).set("always");
        log.say("move", "enemies", 2, roe, "Roe moves to 7 7", false);
        ((BoolSetting) all.find("events.ability.of_enemies")).set(false);
        assertEquals(Arrays.asList("Roe took 3 damage.", "Moves to 6 6", "Roe moves to 7 7"), spoken);
    }

    @Test
    void whatComesToTheTileIsOneLineOfNews() {
        List<String> spoken = new ArrayList<String>();
        SpeechPipeline speech = new SpeechPipeline();
        speech.setTap((text, interrupt, source) -> spoken.add(text));
        GraphNavigator nav = new GraphNavigator(speech);
        Map<String, String> whole = new LinkedHashMap<String, String>(foe);
        foe.replaceAll((k, v) -> null);
        AccessScreen screen = new AccessScreen() {
            @Override
            public String key() {
                return "board";
            }

            @Override
            public boolean isActive() {
                return true;
            }

            @Override
            public void build(GraphBuilder b) {
                b.beginStop("board");
                b.addItem(TILE, foe());
            }
        };
        nav.attach(screen);
        nav.ensureFocus();
        spoken.clear();
        foe.putAll(whole);
        nav.ensureFocus();
        assertEquals(Arrays.asList("Gorgon 2x2, 12/12 Health"), spoken);
        foe.put("health", "8/12 Health");
        nav.ensureFocus();
        assertEquals("Gorgon 2x2, 8/12 Health", spoken.get(1));
        nav.ensureFocus();
        assertEquals(2, spoken.size());
    }
}
