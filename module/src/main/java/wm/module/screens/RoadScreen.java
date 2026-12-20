package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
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
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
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

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphDir;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.module.Game;
import wm.module.world.Units;

/**
 * The Omenroad: the road ahead as the game branches it. Right goes on to what
 * a stop leads to, Left back to what leads there, Up and Down between stops
 * the same way along; Enter on one open from here travels to it.
 */
public final class RoadScreen extends AccessScreen {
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

    @Override
    public int layer() {
        return 1;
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
        new ActorNodes(b, "page").emit(Blocks.of(Game.<Actor>field(screen(), DungeonScreen.class, "canvas"),
                without));
    }

    // ---- the road ----

    private static ControlId id(Dungeon.Page page, Dungeon.Node node) {
        return ControlId.structural(CompositeKey.of("stop", page.pageIndex, node.nodeId));
    }

    private void road(GraphBuilder b, LegacyViewDependencies d, Dungeon.Page page) {
        Dungeon.Node here = null;
        for (int i = 0; i < page.nodes.size; i++) {
            if (isHere(page.nodes.get(i))) {
                here = page.nodes.get(i);
            }
        }
        b.beginStop(ROAD);
        List<Dungeon.Node> order = new ArrayList<Dungeon.Node>();
        for (int i = 0; i < page.nodes.size; i++) {
            order.add(page.nodes.get(i));
        }
        if (here != null && order.remove(here)) {
            order.add(0, here); // where focus lands
        }
        for (Dungeon.Node node : order) {
            b.addNode(id(page, node), stop(d, page, here, node));
        }
        for (Dungeon.Node node : order) {
            link(b, page, node, GraphDir.RIGHT, nearest(node, ahead(page, node)));
            link(b, page, node, GraphDir.LEFT, nearest(node, behind(page, node)));
            link(b, page, node, GraphDir.UP, beside(page, node, -1));
            link(b, page, node, GraphDir.DOWN, beside(page, node, 1));
        }
    }

    private static void link(GraphBuilder b, Dungeon.Page page, Dungeon.Node from, GraphDir way, Dungeon.Node to) {
        if (to != null) {
            b.connect(id(page, from), way, id(page, to));
        }
    }

    private static List<Dungeon.Node> ahead(Dungeon.Page page, Dungeon.Node node) {
        List<Dungeon.Node> out = new ArrayList<Dungeon.Node>();
        for (int i = 0; i < node.nextNodes.size; i++) {
            Dungeon.Node next = page.getNodeById(node.nextNodes.get(i).targetElementId);
            if (next != null) {
                out.add(next);
            }
        }
        return out;
    }

    private static List<Dungeon.Node> behind(Dungeon.Page page, Dungeon.Node node) {
        List<Dungeon.Node> out = new ArrayList<Dungeon.Node>();
        for (int i = 0; i < page.nodes.size; i++) {
            if (ahead(page, page.nodes.get(i)).contains(node)) {
                out.add(page.nodes.get(i));
            }
        }
        return out;
    }

    private static Dungeon.Node nearest(Dungeon.Node to, List<Dungeon.Node> among) {
        Dungeon.Node best = null;
        for (Dungeon.Node n : among) {
            if (best == null || Math.abs(n.position.y - to.position.y) < Math.abs(best.position.y - to.position.y)) {
                best = n;
            }
        }
        return best;
    }

    // The next stop drawn above or below in the same column; the game counts y downwards.
    private static Dungeon.Node beside(Dungeon.Page page, Dungeon.Node node, int way) {
        Dungeon.Node best = null;
        for (int i = 0; i < page.nodes.size; i++) {
            Dungeon.Node n = page.nodes.get(i);
            float off = (n.position.y - node.position.y) * way;
            if (n != node && Math.abs(n.position.x - node.position.x) < 0.5f && off > 0
                    && (best == null || off < (best.position.y - node.position.y) * way)) {
                best = n;
            }
        }
        return best;
    }

    private static boolean isHere(Dungeon.Node node) {
        return node.status == Dungeon.NodeStatus.active || node.status == Dungeon.NodeStatus.activeCompleted;
    }

    // Where a click travels: on from a stop that is done, or the stop itself where it can be done again.
    private static boolean open(Dungeon.Page page, Dungeon.Node here, Dungeon.Node node) {
        if (here == null || here.status != Dungeon.NodeStatus.activeCompleted) {
            return false;
        }
        return node == here ? here.source.repeatableOutcomes != null && here.canExecuteRepeatableOutcome
                : ahead(page, here).contains(node);
    }

    private NodeVtable stop(final LegacyViewDependencies d, final Dungeon.Page page, final Dungeon.Node here,
            final Dungeon.Node node) {
        final boolean open = open(page, here, node);
        final DungeonNodeGraphDisplay graph = display().nodeGraph;
        List<String> said = name(d, node);
        if (isHere(node)) {
            said.add(Loc.get("ui", "road.here"));
        } else if (node.status != Dungeon.NodeStatus.unvisited) {
            said.add(Loc.get("ui", "road.visited"));
        } else if (!open && here != null && !graph.canPathToTargetNodeFromNode(here, node)) {
            said.add(Loc.get("ui", "road.passed"));
        }
        NodeVtable vt = new NodeVtable();
        vt.controlType = open ? ControlTypes.BUTTON : ControlTypes.TEXT;
        vt.speaksOwnPosition = true;
        vt.announcements = Arrays.asList(ActorNodes.part(Actors.join(said), AnnouncementKinds.LABEL));
        vt.selected = new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return isHere(node);
            }
        };
        final Actor drawn = Game.<IntMap<Actor>>field(graph, DungeonNodeGraphDisplay.class, "nodeDisplayLookup")
                .get(node.nodeId);
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                Actor tip = drawn == null ? null : Game.<Actor>field(drawn, drawn.getClass(), "nodeTooltip");
                List<String> out = tip == null ? new ArrayList<String>() : Actors.lines(tip);
                List<String> on = new ArrayList<String>();
                for (Dungeon.Node next : ahead(page, node)) {
                    on.add(Actors.join(name(d, next)));
                }
                if (!on.isEmpty()) {
                    out.add(Loc.get("ui", "road.leads", "to", String.join("; ", on)));
                }
                return out;
            }
        };
        vt.onActivate = !open || drawn == null ? null : new Runnable() {
            @Override
            public void run() {
                Actors.click(drawn);
            }
        };
        return vt;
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
        if (source != null && source.icon != null && (looks == null || !looks.noTooltip)) {
            String title = GameSettings.getScenarioInfo(d.entities) != null && looks != null
                    && looks.tooltipTextOverrideKey != null
                    ? strings.scenarioString(GameSettings.getScenarioInfo(d.entities).id + ".dungeonMode.nodeTooltip."
                            + looks.tooltipTextOverrideKey + ".name")
                    : strings.dynamicOptional("dungeonMode.node." + source.icon + ".name");
            if (title != null) {
                out.add(Actors.clean(strings.processTags(title, d.entities, d.entities.hasAny(Company.class)
                        ? RoleMap.with(Role.company, Company.only(d.entities)) : new RoleMap())));
            }
        }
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
            List<String> said = new ArrayList<String>();
            said.add(Units.name(d, hero));
            said.add(Actors.clean(d.gameStrings.occupation(Status.of(hero), false, 0)));
            said.addAll(Units.vitals(d, Status.of(hero)));
            while (said.remove(null)) {
                continue;
            }
            vt.announcements = Arrays.asList(ActorNodes.part(Actors.join(said), AnnouncementKinds.LABEL));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Units.tooltip(d, hero, EntityTooltip.Mode.overland);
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
