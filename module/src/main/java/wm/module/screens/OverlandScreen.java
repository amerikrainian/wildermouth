package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.CampaignResources;
import com.worldwalkergames.legacy.game.campaign.model.CampaignTime;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.ResourceType;
import com.worldwalkergames.legacy.game.campaign.ui.CampaignHud;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.AbilityBar;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;
import com.worldwalkergames.legacy.ui.CampaignScreen;
import com.worldwalkergames.legacy.ui.OverlandControllerInput;
import com.worldwalkergames.legacy.ui.Screen;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphDir;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.input.InputRegistry;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.KeyOffer;
import wm.core.nav.NavAction;
import wm.core.nav.PointCycle;
import wm.core.nav.QuickLists;
import wm.core.nav.Scanner;
import wm.module.Game;
import wm.module.Lists;
import wm.module.world.Lands;
import wm.module.world.Units;
import wm.module.world.VirtualPad;

/**
 * The campaign's map. Eight keys around S step to the land lying that way
 * (the arrows to the four main ones); where several do, a list of them opens,
 * and the opposite key always leads back. With Shift they stop on the river or
 * range between, where a bridge or pass could go. Standing on a land selects
 * it, so the next stop is what can be done there. Then the heroes, and the
 * calendar with its goals, countdowns and stores. Every land worth a visit is a
 * point of interest, stepped through by keys of its own.
 */
public final class OverlandScreen extends AccessScreen implements PointsScreen {
    private static final Object MAP = "map";
    private static final Object CHOICE = "ways";
    private InputRegistry keys;

    private final GraphNavigator nav;
    private final VirtualPad pad;
    private final AbilityNodes abilities;
    private EID here;
    /** The lands stood on before this one, the latest last. */
    private final List<EID> trail = new ArrayList<EID>();
    // Several lands lie the way pressed: which way from where, and whether their borders were asked for.
    private EID choosingFrom;
    private int choosingWay;
    private boolean choosingBorder;

    public OverlandScreen(GraphNavigator nav, VirtualPad pad, QuickLists lists) {
        this.nav = nav;
        this.pad = pad;
        this.abilities = new AbilityNodes(nav);
        this.points = scanner(lists);
    }

    /** The key action that goes one of the eight ways, clockwise from north, or to the border there. */
    public static String keyId(int eighth, boolean border) {
        return (border ? "map.border." : "map.") + wm.core.nav.Compass.name(eighth, 8);
    }

    /** The key table, for the keys it offers. */
    public void setKeys(InputRegistry keys) {
        this.keys = keys;
    }

    /** The campaign map's dependencies, or null anywhere else. */
    public static LegacyViewDependencies campaign() {
        Object content = Game.content();
        return content instanceof CampaignScreen
                ? Game.<LegacyViewDependencies>field(content, Screen.class, "dependencies") : null;
    }

    private static CampaignHud hud() {
        return Game.field(Game.content(), CampaignScreen.class, "hud");
    }

    private static <T> T part(String name) {
        return Game.<T>field(hud(), CampaignHud.class, name);
    }

    @Override
    public String key() {
        return "overland";
    }

    @Override
    public boolean isActive() {
        LegacyViewDependencies d = campaign();
        return d != null && d.entities != null && d.api != null && d.api.hasBeenWelcomed
                && UISelectionState.any(d.entities) != null && CampaignTime.any(d.entities) != null
                && pad.land() != null;
    }

    @Override
    public Object occasion() {
        return Game.content();
    }

    @Override
    public boolean waitsBeneath() {
        return true;
    }

    @Override
    public int layer() {
        return 1;
    }

    @Override
    public String screenName() {
        return Loc.get("ui", "screen.overland");
    }

    @Override
    public boolean allowsTypeahead() {
        return false;
    }

    @Override
    public Object initialFocusStop() {
        return MAP;
    }

    @Override
    public void build(GraphBuilder b) {
        final LegacyViewDependencies d = campaign();
        if (choosingFrom != null) {
            if (choosingFrom.equals(pad.land()) && choice(b, d)) {
                return;
            }
            choosingFrom = null;
            nav.focusNode(landId(pad.land()), true);
        }
        map(b, d);
        abilities.emit(b, d, OverlandScreen.<AbilityBar>part("abilityBar"), new AbilityNodes.Chosen() {
            @Override
            public void chosen(UISelectionState selection) {
                nav.focusNode(landId(here), true);
            }
        }, landId(here));
        heroes(b, d);
        calendar(b, d);
    }

    // ---- the map: the land in hand and what lies each way ----

    private static ControlId landId(EID id) {
        return ControlId.structural(CompositeKey.of("land", id.toString()));
    }

    private boolean onMap() {
        ControlId id = nav.focusedId();
        return id != null && here != null && id.equals(landId(here));
    }

    private void map(GraphBuilder b, LegacyViewDependencies d) {
        if (!pad.land().equals(here)) {
            boolean follow = onMap();
            here = pad.land();
            if (follow) {
                nav.focusNode(landId(here), true);
            }
        }
        b.beginStop(MAP);
        b.addNode(landId(here), land(d, here));
    }

    // ---- moving over it ----

    /** A direction key, 0 to 7 clockwise from north; border: to the river or range that way, not past it. */
    public void step(int eighth, boolean border) {
        LegacyViewDependencies d = campaign();
        border &= !onBorder(d); // the same way again from a river or range: on to the land beyond
        List<Lands.Way> ways = toward(d, pad.land(), eighth, border);
        if (ways.isEmpty()) {
            return;
        }
        if (ways.size() == 1) {
            take(d, ways.get(0), border);
        } else if (choosingFrom != null && choosingWay == eighth && choosingBorder == border) {
            nav.onAction(NavAction.DOWN); // the same key again: the next of them
        } else {
            choosingFrom = pad.land();
            choosingWay = eighth;
            choosingBorder = border;
            abilities.leave();
            nav.focusNode(choiceId(ways.get(0)), true, true);
        }
    }

    private boolean onBorder(LegacyViewDependencies d) {
        return com.worldwalkergames.legacy.game.campaign.components.TileBorderSegment.byId(d.entities,
                pad.land()) != null;
    }

    private static List<Lands.Way> toward(LegacyViewDependencies d, EID from, int eighth, boolean border) {
        List<Lands.Way> out = new ArrayList<Lands.Way>();
        for (Lands.Way way : Lands.ways(d, from)) {
            if (way.eighth() == eighth && (!border || way.border != null)) {
                out.add(way);
            }
        }
        return out;
    }

    private void take(LegacyViewDependencies d, Lands.Way way, boolean border) {
        if (border) {
            travel(d, way.border, null);
        } else {
            travel(d, way.to, way.crossing());
        }
    }

    /** To a land or border, remembering the one left. */
    private void travel(LegacyViewDependencies d, EID to, String crossing) {
        if (!to.equals(pad.land())) {
            trail.add(pad.land());
        }
        arrive(d, to, crossing);
    }

    private void arrive(LegacyViewDependencies d, EID to, String crossing) {
        choosingFrom = null;
        cameTo = null;
        abilities.leave();
        go(d, to);
        nav.focusNode(landId(to), true, true, crossing);
    }

    /** Backspace: the way you came, jumps and all. */
    private void back(LegacyViewDependencies d) {
        while (!trail.isEmpty()) {
            EID to = trail.remove(trail.size() - 1);
            if (d.entities.entity(to) != null) { // a new campaign has other lands
                arrive(d, to, null);
                return;
            }
        }
    }

    private EID selected;

    /** Every frame on the map: the hero a key of the game's has picked, which it shows only by its portrait. */
    public void tick() {
        LegacyViewDependencies d = campaign();
        UISelectionState s = d == null ? null : UISelectionState.any(d.entities);
        EID now = s == null ? null : s.selectedEntity();
        if (now == null ? selected == null : now.equals(selected)) {
            return;
        }
        selected = now;
        Entity who = now == null ? null : d.entities.entity(now);
        if (who != null && who.contains(Hero.class) && nav.screen() == this && wm.module.GameKeys.justPressed()) {
            nav.say(Units.name(d, who));
        }
    }

    /** S: every land around, and exactly where it lies. */
    public void around() {
        List<String> all = Lands.neighbours(campaign(), pad.land());
        StringBuilder sb = new StringBuilder();
        for (String one : all) {
            sb.append(sb.length() > 0 ? ". " : "").append(one);
        }
        if (sb.length() > 0) {
            nav.say(sb.toString());
        }
    }

    /** Only the directions that lead somewhere, each with where. */
    @Override
    public List<KeyOffer> keys() {
        List<KeyOffer> out = new ArrayList<KeyOffer>();
        final LegacyViewDependencies d = campaign();
        for (int i = 0; i < 8; i++) {
            for (final boolean border : new boolean[] {false, true}) {
                final int eighth = i;
                List<String> names = new ArrayList<String>();
                boolean stops = border && !onBorder(d);
                for (Lands.Way way : toward(d, pad.land(), i, stops)) {
                    names.add(Units.name(d, d.entities.entity(stops ? way.border : way.to)));
                }
                while (names.remove(null)) {
                    continue;
                }
                String key = keys.find(keyId(i, border)).keysDisplay();
                if (names.isEmpty() || key.isEmpty()) {
                    continue;
                }
                names.add(0, Lands.eighthName(i));
                out.add(new KeyOffer("map." + i + border, key, Actors.join(names), new Runnable() {
                            @Override
                            public void run() {
                                step(eighth, border);
                            }
                        }));
            }
        }
        return out;
    }

    // ---- several lands one way ----

    private ControlId choiceId(Lands.Way way) {
        return ControlId.structural(CompositeKey.of("way", choosingWay, choosingBorder, way.to.toString()));
    }

    private boolean choice(GraphBuilder b, final LegacyViewDependencies d) {
        List<Lands.Way> ways = toward(d, choosingFrom, choosingWay, choosingBorder);
        if (ways.isEmpty()) {
            return false;
        }
        final boolean border = choosingBorder;
        b.beginStop(CHOICE);
        b.pushContext(Lands.eighthName(choosingWay));
        for (final Lands.Way way : ways) {
            final EID to = border ? way.border : way.to;
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                @Override
                public String get() {
                    List<String> parts = new ArrayList<String>();
                    // Two rivers may share a name: the land beyond tells them apart.
                    parts.add(border ? Units.name(d, d.entities.entity(way.to)) : way.crossing());
                    parts.add(Lands.line(d, to));
                    while (parts.remove(null)) {
                        continue;
                    }
                    return Actors.join(parts);
                }
            }, AnnouncementKinds.LABEL), terrain(d, to));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Lands.details(d, to);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    take(d, way, border);
                }
            };
            vt.onSecondary = new Runnable() {
                @Override
                public void run() {
                    onCancel();
                }
            };
            b.addItem(choiceId(way), vt);
        }
        b.popContext();
        return true;
    }

    /**
     * Escape: with the list of lands one way open, back to the land it was
     * opened from; anywhere else on the map, back to the land in hand, an
     * ability being aimed put down first. On the land itself it is the game's:
     * its menu.
     */
    @Override
    public boolean onCancel() {
        if (choosingFrom != null) {
            EID from = choosingFrom;
            choosingFrom = null;
            nav.focusNode(landId(from), true, true);
            return true;
        }
        LegacyViewDependencies d = campaign();
        boolean aimed = aiming(d);
        if (aimed) {
            UISelectionState.any(d.entities).setSelectedAction(null);
        }
        if (here != null && !onMap()) {
            nav.focusNode(landId(here), true, true);
            return true;
        }
        return aimed;
    }

    private static NodeAnnouncement terrain(final LegacyViewDependencies d, final EID id) {
        return NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Lands.terrain(d, id);
            }
        }, AnnouncementKinds.VALUE);
    }

    private NodeVtable land(final LegacyViewDependencies d, final EID id) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.speaksOwnPosition = true;
        vt.selected = new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return id.equals(here);
            }
        };
        NodeAnnouncement line = NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Lands.line(d, id);
            }
        }, AnnouncementKinds.LABEL);
        line.live = true;
        NodeAnnouncement whereabouts = NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return id.equals(cameTo) ? Lands.whereabouts(d, cameFrom, id) : null;
            }
        }, AnnouncementKinds.VALUE);
        // Apart from the line, which is read again whenever it changes: the days count down as time runs.
        NodeAnnouncement arrival = NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Lands.arrival(d, id);
            }
        }, AnnouncementKinds.VALUE);
        vt.announcements = Arrays.asList(line, arrival, whereabouts, terrain(d, id),
                NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Lands.exits(d, id);
            }
        }, AnnouncementKinds.TOOLTIP));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Lands.details(d, id);
            }
        };
        vt.onArrow = new NodeVtable.Arrow() {
            @Override
            public void arrow(GraphDir dir) {
                step(dir.ordinal() * 2, false); // up, right, down, left: north, east, south, west
            }
        };
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                back(d);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (aiming(d)) {
                    pad.press();
                } else {
                    nav.focusStop(AbilityNodes.STOP);
                }
            }
        };
        return vt;
    }

    private static boolean aiming(LegacyViewDependencies d) {
        UISelectionState s = UISelectionState.any(d.entities);
        return s.getSelectedAction() != null && s.targetMode == UISelectionState.AbilityTargetMode.MAP;
    }

    // The gamepad's own step onto a land: selects it, or aims the ability in hand at it.
    private void go(LegacyViewDependencies d, EID id) {
        here = id;
        OverlandControllerInput input = part("controllerInput");
        Game.call(input, OverlandControllerInput.class, "selectTileOrSegment", UISelectionState.any(d.entities),
                pad.controller(), id, aiming(d));
    }

    // ---- points of interest: every land worth a visit, by what is there ----

    private final PointCycle.Source<EID> source = new PointCycle.Source<EID>() {
        @Override
        public List<String> categories() {
            List<String> out = new ArrayList<String>();
            for (Lands.Interest why : Lands.Interest.values()) {
                out.add(why.name());
            }
            return out;
        }

        @Override
        public List<EID> points(String category) {
            LegacyViewDependencies d = campaign();
            if (ordered(category)) {
                return Lands.incursionRoutes(d);
            }
            Map<EID, String> goals = Lands.goals(d);
            Array<OverlandTile> all = OverlandTile.allInPlay(d.entities);
            List<EID> out = new ArrayList<EID>();
            for (int i = 0; i < all.size; i++) {
                if (Lands.of(Lands.Interest.valueOf(category), all.get(i), goals)) {
                    out.add(all.get(i).id());
                }
            }
            return out;
        }

        @Override
        public double distance(EID a, EID b) {
            return Lands.distance(campaign(), a, b);
        }

        @Override
        public boolean ordered(String category) {
            return Lands.Interest.incursions.name().equals(category);
        }

        /** By all that is said of it: its name, its sites, its foes and heroes, what it is like. */
        @Override
        public List<String> names(String category, EID land) {
            return Arrays.asList(Lands.line(campaign(), land));
        }
    };
    private final Scanner<EID> points;
    // The land a point key came to, read with where it lies from where the player set out.
    private EID cameTo;
    private EID cameFrom;

    private Scanner<EID> scanner(QuickLists lists) {
        return new Scanner<EID>(source, lists, Lists.MAP, nav) {
            @Override
            protected EID here() {
                return pad.land();
            }

            @Override
            protected boolean snap() {
                return wm.module.settings.ModSettings.get().snapToPoints.get();
            }

            @Override
            protected void go(EID to, EID from, String ahead) {
                travel(campaign(), to, ahead);
                cameTo = from == null ? null : to;
                cameFrom = from;
            }

            @Override
            protected String afar(EID here, EID to) {
                LegacyViewDependencies d = campaign();
                List<String> parts = new ArrayList<String>(Arrays.asList(Lands.line(d, to), Lands.arrival(d, to),
                        Lands.whereabouts(d, here, to)));
                while (parts.remove(null)) {
                    continue;
                }
                return Actors.join(parts);
            }

            @Override
            protected String name(String category) {
                return Loc.get("ui", "overland.points." + category);
            }
        };
    }

    @Override
    public Scanner<?> scanner() {
        return points;
    }

    @Override
    public void category(int step) {
        points.category(step);
    }

    @Override
    public void point(int step) {
        points.point(step);
    }

    // ---- the heroes ----

    private void heroes(GraphBuilder b, final LegacyViewDependencies d) {
        Array<Hero> all = Hero.allInPlay(d.entities);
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
            vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                @Override
                public String get() {
                    return Lands.hero(d, hero);
                }
            }, AnnouncementKinds.LABEL));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Units.tooltip(d, hero,
                            com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode.overland);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    OverlandTile at = OverlandTile.best(d.entities, hero);
                    if (at != null) {
                        travel(d, at.id(), null);
                    }
                }
            };
            vt.onSecondary = new Runnable() {
                @Override
                public void run() {
                    if (CharacterSheetPopup.canView(d, hero)) {
                        d.api.stopTime();
                        d.popUpManager.pushFront(
                                new CharacterSheetPopup(d, hero, null, CharacterSheetPopup.Mode.inGame), false);
                    }
                }
            };
            b.addItem(ControlId.structural(CompositeKey.of("hero", hero.id.toString())), vt);
        }
        b.popContext();
    }

    // ---- the calendar: time, countdowns, goals, stores, the top bar ----

    /** "Year 1, Winter, Day 13". */
    public static String date() {
        return Actors.ownText(OverlandScreen.<Actor>part("currentTimeLabel"));
    }

    private void calendar(GraphBuilder b, final LegacyViewDependencies d) {
        b.beginStop("calendar");
        final CampaignTime time = CampaignTime.in(d.entities);
        NodeVtable clock = new NodeVtable();
        clock.controlType = ControlTypes.BUTTON;
        clock.announcements = Arrays.asList(
                ActorNodes.part(Loc.get("ui", time.isRunning ? "overland.stop" : "overland.advance"),
                        AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return date();
                    }
                }, AnnouncementKinds.VALUE));
        clock.onActivate = new Runnable() {
            @Override
            public void run() {
                if (time.isRunning) {
                    d.api.stopTime();
                } else {
                    d.api.advanceTime();
                }
            }
        };
        b.addItem(ControlId.structural("clock"), clock);
        for (String countdown : new String[] {"doomTrackCountdown", "incursionCountdown"}) {
            final Actor icon = part(countdown);
            if (icon != null && !Actors.tooltip(icon).isEmpty()) {
                b.addLabel(ControlId.structural(countdown), new Supplier<String>() {
                    @Override
                    public String get() {
                        List<String> tip = Actors.tooltip(icon);
                        return tip.isEmpty() ? null : Actors.join(tip);
                    }
                });
            }
        }
        for (final Objective goal : Objective.all(d.entities)) {
            if (goal.type == GameType.CAMPAIGN && goal.visible) {
                b.addItem(ControlId.referenced(goal, CompositeKey.of("goal", goal.objectiveId)), goal(d, goal));
            }
        }
        final String stores = stores(d);
        if (stores != null) {
            b.addLabel(ControlId.structural("stores"), new Supplier<String>() {
                @Override
                public String get() {
                    return stores;
                }
            });
        }
        Actor company = part("companyNameLabel");
        Actor bar = company == null ? null : company.getParent();
        while (bar != null && !(bar instanceof com.worldwalkergames.legacy.game.common.ui.OptionButton)) {
            bar = bar.getParent();
        }
        if (bar != null && bar.getParent() != null) {
            new ActorNodes(b, "topbar").emit(bar.getParent());
        }
        Actor console = Game.field(hud(), CampaignHud.class, "gameConsole");
        Blocks.Item chat = !d.api.isMultiplayer() || console == null ? null
                : Blocks.chat((com.worldwalkergames.legacy.ui.console.Console) console);
        if (chat != null) {
            new ActorNodes(b, "chat").emit(chat);
        }
    }

    /** A goal: its name, its description to review. */
    static NodeVtable goal(final LegacyViewDependencies d, final Objective goal) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.announcements = Arrays.asList(ActorNodes.part(
                Actors.clean(d.gameStrings.objectiveName(d.entities, goal)), AnnouncementKinds.LABEL));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                String text = Actors.clean(d.gameStrings.objectiveDescription(d.entities, goal));
                return text == null ? new ArrayList<String>() : Arrays.asList(text.split("\n"));
            }
        };
        return vt;
    }

    // What the company owns, "3 Hides, 1 Ingot": nothing for what it has none of.
    private static String stores(LegacyViewDependencies d) {
        List<String> out = new ArrayList<String>();
        if (!d.entities.hasAny(CampaignResources.class)) {
            return null;
        }
        for (Map.Entry<ResourceType, CampaignResources.Resource> e : CampaignResources.in(d.entities).owned
                .entrySet()) {
            int n = e.getValue().amount;
            if (n != 0) {
                out.add(n + " " + Actors.clean(d.gameStrings.dynamic(n == 1 ? e.getKey().singularKey
                        : e.getKey().pluralKey)));
            }
        }
        return out.isEmpty() ? null : Actors.join(out);
    }
}
