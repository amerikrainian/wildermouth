package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntMap;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.Company;
import com.worldwalkergames.legacy.game.campaign.model.GameSettings;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Threat;
import com.worldwalkergames.legacy.game.campaign.ui.CalamitiesPopup;
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.common.ui.UnitPortraits;
import com.worldwalkergames.legacy.game.dungeon.Dungeon;
import com.worldwalkergames.legacy.game.dungeon.DungeonDisplay;
import com.worldwalkergames.legacy.game.dungeon.DungeonNodeGraphDisplay;
import com.worldwalkergames.legacy.game.dungeon.DungeonScreen;
import com.worldwalkergames.legacy.game.dungeon.DungeonTemplate;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.ui.Screen;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphDir;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.RoadCursor;
import wm.module.Game;
import wm.core.settings.Announcements;
import wm.module.settings.ModSettings;
import wm.module.settings.Parts;
import wm.module.settings.RoadSettings;
import wm.module.world.Units;

/**
 * The Omenroad. The arrows go between the stops open from here, and Enter
 * travels to one. The review keys look over the whole road with a cursor of
 * their own, moving nobody: on, back, and between the branches of a fork,
 * which is said to be a choice.
 */
public final class RoadScreen extends AccessScreen implements PointsScreen {
    private static final Object ROAD = "road";

    private static Object screen() {
        Object content = Game.content();
        return content instanceof DungeonScreen ? content : null;
    }

    private static LegacyViewDependencies deps() {
        return Game.field(screen(), Screen.class, "dependencies");
    }

    private static DungeonDisplay display() {
        return Game.field(screen(), DungeonScreen.class, "display");
    }

    private static Dungeon.Page page() {
        LegacyViewDependencies d = deps();
        Dungeon dungeon = d == null || d.entities == null ? null : Dungeon.any(d.entities);
        return dungeon == null ? null : dungeon.currentPage;
    }

    @Override
    public String key() {
        return "road";
    }

    @Override
    public boolean isActive() {
        return screen() != null && display() != null && display().nodeGraph != null && page() != null;
    }

    @Override
    public Object occasion() {
        return page().pageIndex;
    }

    @Override
    public boolean waitsBeneath() {
        return true;
    }

    /** Over the calamities while they are slid out of the way to show the road. */
    @Override
    public int layer() {
        return aside() == null ? 1 : 10 + PopupScreen.LEVELS;
    }

    // The calamities' View Map: their list slides down and the road is seen over it, to look at and not to travel.
    private static CalamitiesPopup aside() {
        List<IPopUp> all = Game.popups();
        IPopUp top = all.isEmpty() ? null : all.get(all.size() - 1);
        Float slid = !(top instanceof CalamitiesPopup) ? null
                : Game.<Float>field(top, CalamitiesPopup.class, "hidingTarget");
        return slid == null || slid == 0f ? null : (CalamitiesPopup) top;
    }

    @Override
    public boolean onCancel() {
        CalamitiesPopup aside = aside();
        if (aside == null) {
            return false;
        }
        Game.set(aside, CalamitiesPopup.class, "hidingTarget", 0f); // what the button does the second time
        return true;
    }

    /** The page's own title. */
    @Override
    public String screenName() {
        List<String> lines = Blocks.lines(display(), Arrays.<Actor>asList(display().nodeGraph));
        return lines.isEmpty() ? null : lines.get(0);
    }

    @Override
    public boolean allowsTypeahead() {
        return false;
    }

    @Override
    public Object initialFocusStop() {
        return ROAD;
    }

    @Override
    public void build(GraphBuilder b) {
        final LegacyViewDependencies d = deps();
        road(b, d, page());
        if (aside() != null) {
            NodeVtable back = new NodeVtable();
            back.controlType = ControlTypes.BUTTON;
            back.announcements = Arrays.asList(ActorNodes.part(Loc.get("ui", "road.back"), AnnouncementKinds.LABEL));
            back.onActivate = new Runnable() {
                @Override
                public void run() {
                    onCancel();
                }
            };
            b.beginStop("back");
            b.addItem(ControlId.structural("back"), back);
            return;
        }
        heroes(b, d);
        b.beginStop("page");
        List<Actor> without = new ArrayList<Actor>();
        without.add(display());
        // The heroes have a group of their own.
        Object portraits = Game.field(screen(), DungeonScreen.class, "unitPortraits");
        Array<?> cards = portraits == null ? new Array<Object>()
                : Game.<Array<?>>field(portraits, UnitPortraits.class, "heroCards");
        for (int i = 0; i < cards.size; i++) {
            without.add((Actor) cards.get(i));
        }
        for (String part : new String[] {"gameConsole", "topParticleStageUI", "bottomParticleStageUI"}) {
            Object found = Game.field(screen(), DungeonScreen.class, part);
            if (found instanceof Actor) {
                without.add((Actor) found);
            }
        }
        new ActorNodes(b, "page").emit(page(d, without));
    }

    // Resources and battle modifiers stand under buttons that fold them away, to clear the view of the road: here
    // each is a heading, with what is under it always read.
    private static List<List<Blocks.Item>> page(LegacyViewDependencies d, List<Actor> without) {
        Actor canvas = Game.field(screen(), DungeonScreen.class, "canvas");
        List<String> headings = Arrays.asList(Actors.clean(d.gameStrings.ui("intervalArchive.resourceGainTitle")),
                Actors.clean(d.gameStrings.ui("CombatModifierCardDrawDialog.title")));
        List<Actor> folded = new ArrayList<Actor>();
        for (List<Blocks.Item> row : Blocks.of(canvas, without)) {
            for (Blocks.Item item : row) {
                if (heads(item, headings)) {
                    for (Actor beside : item.actor.getParent().getChildren().toArray()) {
                        if (!beside.isVisible()) {
                            folded.add(beside);
                        }
                    }
                }
            }
        }
        List<List<Blocks.Item>> rows = new ArrayList<List<Blocks.Item>>();
        try {
            for (Actor list : folded) {
                list.setVisible(true);
            }
            for (List<Blocks.Item> row : Blocks.of(canvas, without)) {
                List<Blocks.Item> out = new ArrayList<Blocks.Item>();
                for (Blocks.Item item : row) {
                    out.add(heads(item, headings) ? new Blocks.Item(item.actor, false, Actors.joined(item.actor)) : item);
                }
                rows.add(out);
            }
        } finally {
            for (Actor list : folded) {
                list.setVisible(false);
            }
        }
        return rows;
    }

    private static boolean heads(Blocks.Item item, List<String> headings) {
        return item.control && item.actor instanceof OptionButton && headings.contains(Actors.joined(item.actor));
    }

    // ---- the road: the stops open from here, and a cursor that looks over all of it ----

    private static ControlId id(Dungeon.Page page, Dungeon.Node node) {
        return ControlId.structural(CompositeKey.of("stop", page.pageIndex, node.nodeId));
    }

    private final GraphNavigator nav;
    private boolean onRoad; // focus is on a stop: the review keys look over the road
    private int cursorPage = -1;
    private Integer cursorHere;
    private Object ledFrom; // the stop the open ones were last led to from
    private final Set<Integer> marked = new LinkedHashSet<Integer>();

    private final RoadCursor.Road<Integer> way = new RoadCursor.Road<Integer>() {
        @Override
        public List<Integer> ahead(Integer stop) {
            List<Integer> out = new ArrayList<Integer>();
            Dungeon.Page page = page();
            Dungeon.Node node = page.getNodeById(stop);
            for (int i = 0; node != null && i < node.nextNodes.size; i++) {
                Dungeon.Node next = page.getNodeById(node.nextNodes.get(i).targetElementId);
                if (next != null) {
                    out.add(next.nodeId);
                }
            }
            return drawn(page, out);
        }

        @Override
        public List<Integer> behind(Integer stop) {
            List<Integer> out = new ArrayList<Integer>();
            Dungeon.Page page = page();
            for (int i = 0; i < page.nodes.size; i++) {
                if (ahead(page.nodes.get(i).nodeId).contains(stop)) {
                    out.add(page.nodes.get(i).nodeId);
                }
            }
            return drawn(page, out);
        }

        @Override
        public boolean visited(Integer stop) {
            return page().getNodeById(stop).status != Dungeon.NodeStatus.unvisited;
        }
    };
    private final RoadCursor<Integer> cursor = new RoadCursor<Integer>(way);

    public RoadScreen(GraphNavigator nav) {
        this.nav = nav;
    }

    // From the top of the page down; the game counts y downwards.
    private static List<Integer> drawn(final Dungeon.Page page, List<Integer> stops) {
        Collections.sort(stops, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Float.compare(page.getNodeById(a).position.y, page.getNodeById(b).position.y);
            }
        });
        return stops;
    }

    private static Dungeon.Node here(Dungeon.Page page) {
        for (int i = 0; i < page.nodes.size; i++) {
            if (isHere(page.nodes.get(i))) {
                return page.nodes.get(i);
            }
        }
        return null;
    }

    private static boolean isHere(Dungeon.Node node) {
        return node.status == Dungeon.NodeStatus.active || node.status == Dungeon.NodeStatus.activeCompleted;
    }

    // What a click travels to, on from a stop that is done.
    private List<Dungeon.Node> open(Dungeon.Page page, Dungeon.Node here) {
        List<Dungeon.Node> out = new ArrayList<Dungeon.Node>();
        if (here != null && here.status == Dungeon.NodeStatus.activeCompleted) {
            for (Integer next : way.ahead(here.nodeId)) {
                out.add(page.getNodeById(next));
            }
        }
        return out;
    }

    private void road(GraphBuilder b, final LegacyViewDependencies d, final Dungeon.Page page) {
        final Dungeon.Node here = here(page);
        if (cursorPage != page.pageIndex || !Objects.equals(cursorHere, here == null ? null : here.nodeId)) {
            if (cursorPage != page.pageIndex) {
                marked.clear();
            }
            cursorPage = page.pageIndex;
            cursorHere = here == null ? null : here.nodeId;
            cursor.put(cursorHere != null ? cursorHere : page.nodes.first().nodeId, null);
        }
        List<Dungeon.Node> open = open(page, here);
        // Having come to a stop and done with it, the player is put before the ones it leads to.
        Object now = open.isEmpty() ? null : id(page, here);
        if (now != null && !now.equals(ledFrom)) {
            if (ledFrom != null) {
                nav.focusNode(id(page, open.get(0)), true);
            }
            ledFrom = now;
        }
        b.beginStop(ROAD);
        if (open.isEmpty()) {
            Dungeon.Node only = here != null ? here : page.nodes.first();
            b.addItem(id(page, only), stop(d, page, here, only, false));
            return;
        }
        boolean at = named(d, here);
        if (at) {
            b.pushContext("at", new Supplier<String>() {
                @Override
                public String get() {
                    // That stop says itself that the player is there.
                    return id(page, here).equals(nav.focusedId()) ? null
                            : Loc.get("ui", "road.at", "stop", Actors.join(name(d, here)));
                }
            });
        }
        // The choice is a group of its own, said again on coming back to it from the stop the player is on.
        if (open.size() > 1) {
            b.pushContext(Loc.get("ui", "road.choice"));
        }
        for (Dungeon.Node node : open) {
            b.addNode(id(page, node), stop(d, page, here, node, true));
        }
        if (open.size() > 1) {
            b.popContext();
        }
        // Left of them, as it is drawn, the stop the player is on; it may be there to be done again.
        NodeVtable where = stop(d, page, here, here,
                here.source.repeatableOutcomes != null && here.canExecuteRepeatableOutcome);
        if (where.onActivate != null) {
            where.controlType = ControlTypes.BUTTON;
        }
        b.addNode(id(page, here), where);
        for (int i = 0; i < open.size(); i++) {
            b.connect(id(page, open.get(i)), GraphDir.LEFT, id(page, here));
            if (i > 0) {
                b.connect(id(page, open.get(i)), GraphDir.UP, id(page, open.get(i - 1)));
                b.connect(id(page, open.get(i - 1)), GraphDir.DOWN, id(page, open.get(i)));
            }
        }
        b.connect(id(page, here), GraphDir.RIGHT, id(page, open.get(0)));
        if (at) {
            b.popContext();
        }
    }

    private NodeVtable stop(final LegacyViewDependencies d, final Dungeon.Page page, final Dungeon.Node here,
            final Dungeon.Node node, boolean open) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        final Map<String, String> facts = facts(d, page, node.nodeId,
                here == null ? Collections.<Integer>emptyList() : way.ahead(here.nodeId));
        FactNodes.give(vt, STOP, new FactNodes.Facts() {
            @Override
            public Map<String, String> of(String readout) {
                return facts;
            }
        }, null, null);
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                onRoad = true;
                cursor.put(node.nodeId, here == null ? null : here.nodeId);
            }
        };
        vt.onBlur = new Runnable() {
            @Override
            public void run() {
                onRoad = false;
            }
        };
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return details(node);
            }
        };
        final Actor drawn = drawn(node);
        vt.onActivate = !open || drawn == null || aside() != null ? null : new Runnable() {
            @Override
            public void run() {
                Actors.click(drawn);
            }
        };
        // The review keys are the road's here, so what a stop's tooltip says is read by the details key.
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                Dungeon.Node seen = page.getNodeById(cursor.at());
                List<String> lines = details(seen);
                String name = Actors.join(name(d, seen));
                if (lines.isEmpty() || !lines.get(0).equals(name)) {
                    lines.add(0, name); // the tooltip is not always headed by it
                }
                nav.say(String.join("\n", lines));
            }
        };
        return vt;
    }

    private static Actor drawn(Dungeon.Node node) {
        return Game.<IntMap<Actor>>field(display().nodeGraph, DungeonNodeGraphDisplay.class, "nodeDisplayLookup")
                .get(node.nodeId);
    }

    private static List<String> details(Dungeon.Node node) {
        Actor drawn = drawn(node);
        Actor tip = drawn == null ? null : Game.<Actor>field(drawn, drawn.getClass(), "nodeTooltip");
        return tip == null ? new ArrayList<String>() : Actors.lines(tip);
    }

    /** A stop in a line: its mark, what is there, whether it was passed, and which marks this branch keeps or gives up. */
    private String describe(LegacyViewDependencies d, Dungeon.Page page, Integer stop, List<Integer> branches) {
        Map<String, String> facts = facts(d, page, stop, branches);
        String said = ModSettings.get().announcements.compose(STOP, facts);
        return said != null ? said : facts.get(Parts.LABEL);
    }

    private static final String STOP = Announcements.MAP + "." + Parts.STOP;

    private Map<String, String> facts(LegacyViewDependencies d, Dungeon.Page page, Integer stop,
            List<Integer> branches) {
        Dungeon.Node node = page.getNodeById(stop);
        Dungeon.Node here = here(page);
        Map<String, String> out = new java.util.HashMap<String, String>();
        if (marked.contains(stop)) {
            out.put(Parts.MARKED, Loc.get("ui", "road.marked"));
        }
        out.put(Parts.LABEL, Actors.join(name(d, node)));
        if (isHere(node)) {
            out.put(Parts.STOP_STATE, Loc.get("ui", "road.here"));
        } else if (node.status != Dungeon.NodeStatus.unvisited) {
            out.put(Parts.STOP_STATE, Loc.get("ui", "road.visited"));
        } else if (here != null && !RoadCursor.reach(way, here.nodeId).containsKey(stop)) {
            out.put(Parts.STOP_STATE, Loc.get("ui", "road.passed"));
        }
        if (!marked.isEmpty()) {
            Set<Integer> kept = new LinkedHashSet<Integer>(RoadCursor.reach(way, stop).keySet());
            kept.retainAll(marked);
            Set<Integer> lost = new LinkedHashSet<Integer>();
            for (Integer other : branches) {
                if (!other.equals(stop)) {
                    lost.addAll(RoadCursor.reach(way, other).keySet());
                    lost.add(other);
                }
            }
            lost.retainAll(marked);
            lost.removeAll(kept);
            lost.remove(stop);
            out.put(Parts.LEADS_TO, marks("road.to", d, page, kept));
            out.put(Parts.GIVES_UP, marks("road.from", d, page, lost));
        }
        return out;
    }

    private static String marks(String key, LegacyViewDependencies d, Dungeon.Page page, Set<Integer> stops) {
        List<String> names = new ArrayList<String>();
        for (Integer stop : stops) {
            names.add(Actors.join(name(d, page.getNodeById(stop))));
        }
        return names.isEmpty() ? null : Loc.get("ui", key, "stops", String.join("; ", names));
    }

    // ---- the cursor's keys ----

    /** Whether the review keys look over the road now, focus being on it. */
    public boolean viewing() {
        return onRoad && nav.screen() == this;
    }

    /** Right goes on along the road, Left back; Up and Down go between the branches of a fork. */
    public void look(GraphDir dir) {
        RoadSettings how = ModSettings.get().road;
        if (dir == GraphDir.UP || dir == GraphDir.DOWN) {
            if (cursor.branch(dir == GraphDir.UP ? -1 : 1)) {
                sayCursor(Collections.<Integer>emptyList(), false, null);
            }
            return;
        }
        RoadCursor.Walk<Integer> walk = dir == GraphDir.RIGHT ? cursor.on(how.follow.get())
                : cursor.back(how.followBack.get());
        if (walk != null) {
            sayCursor(dir == GraphDir.RIGHT || how.tellBack.get() ? walk.passed : Collections.<Integer>emptyList(),
                    walk.choice, null);
        }
    }

    private void sayCursor(List<Integer> passed, boolean choice, String last) {
        LegacyViewDependencies d = deps();
        Dungeon.Page page = page();
        List<String> stops = new ArrayList<String>(); // each is several words with commas of their own
        for (Integer stop : passed) {
            stops.add(Actors.join(name(d, page.getNodeById(stop))));
        }
        List<String> said = new ArrayList<String>();
        if (choice) {
            said.add(Loc.get("ui", "road.choice"));
        }
        said.add(describe(d, page, cursor.at(), cursor.branches()));
        if (last != null) {
            said.add(last);
        }
        stops.add(Actors.join(said));
        nav.say(String.join("; ", stops));
    }

    /** The fewest and the most of each kind of stop any one way on from the cursor holds. */
    public void summary() {
        final LegacyViewDependencies d = deps();
        final Dungeon.Page page = page();
        List<String> said = new ArrayList<String>();
        for (Map.Entry<String, int[]> kind : RoadCursor.tally(way, new RoadCursor.Kinds<Integer>() {
            @Override
            public Set<String> of(Integer stop) {
                return kinds(d, page.getNodeById(stop));
            }
        }, cursor.at()).entrySet()) {
            int least = kind.getValue()[0];
            int most = kind.getValue()[1];
            said.add(least == most ? Loc.get("ui", "road.exact", "kind", kind.getKey(), "n", least)
                    : Loc.get("ui", "road.range", "kind", kind.getKey(), "min", least, "max", most));
        }
        if (!said.isEmpty()) {
            nav.say(Actors.join(said));
        }
    }

    /** Mark the stop the cursor is on, or take its mark off. */
    public void mark() {
        Integer stop = cursor.at();
        if (marked.remove(stop)) {
            nav.say(Actors.join(Arrays.asList(Loc.get("ui", "road.unmarked"),
                    describe(deps(), page(), stop, cursor.branches()))));
        } else {
            marked.add(stop);
            sayCursor(Collections.<Integer>emptyList(), false, null);
        }
    }

    public void clearMarks() {
        if (!marked.isEmpty()) {
            marked.clear();
            nav.say(Loc.get("ui", "road.marks_cleared"));
        }
    }

    // ---- points of interest: what can still be come to, by what it is ----

    private String kind; // null: every stop

    private List<Integer> points(String of) {
        LegacyViewDependencies d = deps();
        final Dungeon.Page page = page();
        Dungeon.Node here = here(page);
        List<Integer> out = new ArrayList<Integer>();
        for (Integer stop : here == null ? Collections.<Integer>emptySet() : RoadCursor.reach(way, here.nodeId).keySet()) {
            Set<String> kinds = kinds(d, page.getNodeById(stop));
            if (of == null ? named(d, page.getNodeById(stop)) : kinds.contains(of)) {
                out.add(stop);
            }
        }
        Collections.sort(out, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return order(page, a, b);
            }
        });
        return out;
    }

    private static int order(Dungeon.Page page, Integer a, Integer b) {
        Dungeon.Node one = page.getNodeById(a);
        Dungeon.Node two = page.getNodeById(b);
        // Stops as far along are drawn a little askew of one another.
        int along = Math.round(one.position.x / COLUMN) - Math.round(two.position.x / COLUMN);
        return along != 0 ? along : Float.compare(one.position.y, two.position.y);
    }

    private static final float COLUMN = 1.9f; // how far apart the game lays the stops of a page

    /** None: its categories are kinds already, and it goes along the road. */
    @Override
    public wm.core.nav.Scanner<?> scanner() {
        return null;
    }

    @Override
    public void category(int step) {
        LegacyViewDependencies d = deps();
        Dungeon.Page page = page();
        List<String> all = new ArrayList<String>();
        all.add(null);
        for (Integer stop : points(null)) {
            for (String of : kinds(d, page.getNodeById(stop))) {
                if (!all.contains(of)) {
                    all.add(of);
                }
            }
        }
        kind = all.get(Math.floorMod(Math.max(0, all.indexOf(kind)) + step, all.size()));
        nav.say(Loc.get("ui", "points.category", "name", kind == null ? Loc.get("ui", "road.all") : kind, "n",
                points(kind).size()));
    }

    @Override
    public void point(int step) {
        Dungeon.Page page = page();
        List<Integer> all = points(kind);
        if (all.isEmpty() && kind != null) {
            kind = null; // the last of its kind is behind
            all = points(null);
        }
        if (all.isEmpty()) {
            return;
        }
        int to = all.indexOf(cursor.at());
        if (to >= 0) {
            to = Math.floorMod(to + step, all.size());
        } else {
            // From a stop that is none of them: the next along the road, or the one before.
            int past = 0;
            while (past < all.size() && order(page, all.get(past), cursor.at()) < 0) {
                past++;
            }
            to = Math.floorMod(step > 0 ? past : past - 1, all.size());
        }
        cursor.put(all.get(to), null);
        int far = RoadCursor.reach(way, here(page).nodeId).get(cursor.at());
        sayCursor(Collections.<Integer>emptyList(), cursor.choice(),
                far == 1 ? Loc.get("ui", "road.next") : Loc.get("ui", "road.on", "n", far));
    }

    // ---- what a stop is ----

    private static boolean named(LegacyViewDependencies d, Dungeon.Node node) {
        List<String> name = name(d, node);
        return !(name.size() == 1 && name.get(0).equals(Loc.get("ui", "road.unnamed")));
    }

    /** What a stop counts as: a fight or a hard one or the boss, and what it gives. */
    private static Set<String> kinds(LegacyViewDependencies d, Dungeon.Node node) {
        Set<String> out = new LinkedHashSet<String>();
        DungeonTemplate.DungeonNode source = node.source;
        DungeonTemplate.SpecifyNodeVisuals looks = source == null ? null : source.specifyNodeVisuals;
        if (!named(d, node)) {
            // Where the player has been needs no count, and the start of a page is no stop of its own.
            if (node.status == Dungeon.NodeStatus.unvisited) {
                out.add(Loc.get("ui", "road.unnamed"));
            }
            return out;
        }
        boolean fight = fights(d, node);
        if (looks != null && looks.isBossFight) {
            out.add(Loc.get("ui", "road.boss"));
        } else if (fight && looks != null && looks.isHardFight) {
            out.add(Actors.clean(d.gameStrings.ui("dungeonMode.hardFight")));
        } else if (fight) {
            out.add(Loc.get("ui", "road.fight"));
        }
        out.add(gives(d, node));
        out.remove(null);
        return out;
    }

    private static boolean fights(LegacyViewDependencies d, Dungeon.Node node) {
        Threat foes = node.source == null || node.source.fight == null || node.foes == null ? null
                : Threat.byId(d.entities, node.foes);
        return foes != null && foes.flavor != null;
    }

    // The title of the stop's tooltip: "Campfire", "Chest".
    private static String gives(LegacyViewDependencies d, Dungeon.Node node) {
        GameStrings strings = d.gameStrings;
        DungeonTemplate.DungeonNode source = node.source;
        DungeonTemplate.SpecifyNodeVisuals looks = source == null ? null : source.specifyNodeVisuals;
        if (source == null || source.icon == null || looks != null && looks.noTooltip) {
            return null;
        }
        String title = GameSettings.getScenarioInfo(d.entities) != null && looks != null
                && looks.tooltipTextOverrideKey != null
                ? strings.scenarioString(GameSettings.getScenarioInfo(d.entities).id + ".dungeonMode.nodeTooltip."
                        + looks.tooltipTextOverrideKey + ".name")
                : strings.dynamicOptional("dungeonMode.node." + source.icon + ".name");
        return title == null ? null : Actors.clean(strings.processTags(title, d.entities,
                d.entities.hasAny(Company.class) ? RoleMap.with(Role.company, Company.only(d.entities)) : new RoleMap()));
    }

    // The foes to fight there, then what it gives: the lines the stop's tooltip is titled with.
    private static List<String> name(LegacyViewDependencies d, Dungeon.Node node) {
        GameStrings strings = d.gameStrings;
        List<String> out = new ArrayList<String>();
        DungeonTemplate.DungeonNode source = node.source;
        DungeonTemplate.SpecifyNodeVisuals looks = source == null ? null : source.specifyNodeVisuals;
        Threat foes = source == null || source.fight == null || node.foes == null ? null
                : Threat.byId(d.entities, node.foes);
        if (foes != null && foes.flavor != null) {
            out.add(Actors.clean(strings.dynamic(foes.flavor.name() + ".plural")));
        }
        if (looks != null && looks.isBossFight) {
            out.add(Loc.get("ui", "road.boss"));
        } else if (foes != null && looks != null && looks.isHardFight) {
            out.add(Actors.clean(strings.ui("dungeonMode.hardFight")));
        }
        out.add(gives(d, node));
        for (int i = 0; node.extraRewards != null && i < node.extraRewards.size; i++) {
            com.worldwalkergames.legacy.server.context.SceneryIndex.SceneryInfo thing = d.dataContext.sceneryIndex.queryById(
                    node.extraRewards.get(i).sceneryId);
            if (thing != null) {
                out.add(Actors.clean(strings.dynamic("scenery." + thing.image)));
            }
        }
        while (out.remove(null)) {
            continue;
        }
        if (out.isEmpty()) {
            out.add(Loc.get("ui", "road.unnamed"));
        }
        return out;
    }

    // ---- the heroes ----

    private static void heroes(GraphBuilder b, final LegacyViewDependencies d) {
        Array<Hero> all = Hero.allAlive(d.entities);
        if (all.size == 0) {
            return;
        }
        b.beginStop("heroes");
        b.pushContext(Loc.get("ui", "battle.heroes"));
        for (int i = 0; i < all.size; i++) {
            final Entity hero = all.get(i).entity();
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            vt.subject = hero;
            FactNodes.give(vt, Announcements.MAP + "." + Parts.MAP_HERO, new FactNodes.Facts() {
                @Override
                public Map<String, String> of(String readout) {
                    return wm.module.world.Lands.who(d, hero, readout);
                }
            }, null, Parts.MAP_HERO);
            vt.sections = new Supplier<Map<String, List<String>>>() {
                @Override
                public Map<String, List<String>> get() {
                    return Units.sections(d, hero, EntityTooltip.Mode.overland);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    d.popUpManager.pushFront(
                            new CharacterSheetPopup(d, hero, null, CharacterSheetPopup.Mode.inGame), false);
                }
            };
            vt.onSecondary = vt.onActivate;
            b.addItem(ControlId.structural(CompositeKey.of("hero", hero.id.toString())), vt);
        }
        b.popContext();
    }
}
