package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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
import com.worldwalkergames.legacy.game.campaign.model.GameSettings;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.Party;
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
import wm.core.settings.Announcements;
import wm.module.Game;
import wm.module.Lists;
import wm.module.settings.ModSettings;
import wm.module.settings.Parts;
import wm.module.world.Lands;
import wm.module.world.Units;
import wm.module.world.VirtualPad;

/**
 * The campaign's map. Eight keys around S step to the land lying that way
 * (the arrows to the four main ones), or first to the river or range between,
 * where a bridge or pass could go; where several do, a list of them opens, and
 * the opposite key always leads back. Standing on a land selects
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
    private final wm.module.sound.BoardSounds sounds;
    private EID here;
    /** The lands stood on before this one, the latest last. */
    private final List<EID> trail = new ArrayList<EID>();
    // Several stops lie the way pressed: which way from where.
    private EID choosingFrom;
    private int choosingWay;

    public OverlandScreen(GraphNavigator nav, VirtualPad pad, QuickLists lists, wm.module.sound.BoardSounds sounds) {
        this.sounds = sounds;
        this.nav = nav;
        this.pad = pad;
        this.abilities = new AbilityNodes(nav);
        this.points = scanner(lists);
    }

    /** The key action that goes one of the eight ways, clockwise from north. */
    public static String keyId(int eighth) {
        return "map." + wm.core.nav.Compass.name(eighth, 8);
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
        if (partyInHand != null && d.entities.entity(partyInHand) == null) {
            partyInHand = null; // disbanded, or arrived: its commands are gone, and the land it is on is told
            abilities.leave();
            if (partyAt != null && !aiming(d)) {
                go(d, partyAt);
                nav.focusNode(landId(partyAt), true);
            }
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

    /** A direction key, 0 to 7 clockwise from north: to the river or range that way, else the land. */
    public void step(int eighth) {
        LegacyViewDependencies d = campaign();
        List<Lands.Way> ways = toward(d, pad.land(), eighth);
        if (ways.isEmpty()) {
            return;
        }
        if (ways.size() == 1) {
            take(d, ways.get(0));
        } else if (choosingFrom != null && choosingWay == eighth) {
            nav.onAction(NavAction.DOWN); // the same key again: the next of them
        } else {
            choosingFrom = pad.land();
            choosingWay = eighth;
            abilities.leave();
            nav.focusNode(choiceId(ways.get(0)), true, true);
        }
    }

    private static List<Lands.Way> toward(LegacyViewDependencies d, EID from, int eighth) {
        List<Lands.Way> out = new ArrayList<Lands.Way>();
        for (Lands.Way way : Lands.ways(d, from)) {
            if (way.eighth() == eighth) {
                out.add(way);
            }
        }
        return out;
    }

    private void take(LegacyViewDependencies d, Lands.Way way) {
        travel(d, way.next(), way.border == null ? way.crossing() : null);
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
        if (s != null && nav.screen() == this) {
            parties(d, s);
        }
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
            final int eighth = i;
            List<String> names = new ArrayList<String>();
            for (Lands.Way way : toward(d, pad.land(), i)) {
                names.add(Units.name(d, d.entities.entity(way.next())));
            }
            while (names.remove(null)) {
                continue;
            }
            String key = keys.find(keyId(i)).keysDisplay();
            if (names.isEmpty() || key.isEmpty()) {
                continue;
            }
            names.add(0, Lands.eighthName(i));
            out.add(new KeyOffer("map." + i, key, Actors.join(names), new Runnable() {
                @Override
                public void run() {
                    step(eighth);
                }
            }));
        }
        return out;
    }

    // ---- several lands one way ----

    private ControlId choiceId(Lands.Way way) {
        return ControlId.structural(CompositeKey.of("way", choosingWay, way.to.toString()));
    }

    private boolean choice(GraphBuilder b, final LegacyViewDependencies d) {
        List<Lands.Way> ways = toward(d, choosingFrom, choosingWay);
        if (ways.isEmpty()) {
            return false;
        }
        b.beginStop(CHOICE);
        b.pushContext(Lands.eighthName(choosingWay));
        for (final Lands.Way way : ways) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            // A river or range by the land beyond it: two of them may have the one name.
            land(vt, d, way.next(), way.border != null ? Units.name(d, d.entities.entity(way.to)) : way.crossing(), false);
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    take(d, way);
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

    // Said again whenever one changes; not the days, which count down as time runs.
    private static final List<String> LIVE = Arrays.asList(Parts.LABEL, Parts.GOALS, Parts.LAND_STATE, Parts.SITES,
            Parts.LANDMARKS, Parts.PROVIDES, Parts.THREATS, Parts.INCURSION, Parts.DEFENSE, Parts.HEROES, Parts.WORK);

    // crossing: said ahead of the name, where several lands lie one way: what is between, or for a border the
    // land beyond, since two rivers may share a name.
    private void land(NodeVtable vt, final LegacyViewDependencies d, final EID id, final String crossing,
            final boolean onMap) {
        String kind = Lands.kind(d, id);
        final String spoken = Announcements.MAP + "." + kind;
        FactNodes.give(vt, spoken, new FactNodes.Facts() {
            @Override
            public Map<String, String> of(String readout) {
                Map<String, String> facts = Lands.facts(d, id);
                facts.put(Parts.CROSSING, crossing);
                facts.put(Parts.TERRAIN, Lands.terrain(d, id));
                if (onMap) {
                    facts.put(Parts.ARRIVAL, Lands.arrival(d, id));
                    facts.put(Parts.WAY, id.equals(cameTo) ? Lands.whereabouts(d, cameFrom, id) : null);
                    // A line of its own in the control buffer.
                    facts.put(Parts.EXITS, spoken.equals(readout) ? Lands.exits(d, id) : null);
                }
                return facts;
            }
        }, onMap ? LIVE : null, kind);
        vt.sections = new Supplier<Map<String, List<String>>>() {
            @Override
            public Map<String, List<String>> get() {
                Map<String, List<String>> sections = Lands.sections(d, id);
                if (!onMap) {
                    sections.remove(Parts.EXITS);
                }
                return sections;
            }
        };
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
        land(vt, d, id, null, true);
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                sounds.land(d, id);
            }
        };
        vt.onArrow = new NodeVtable.Arrow() {
            @Override
            public void arrow(GraphDir dir) {
                step(dir.ordinal() * 2); // up, right, down, left: north, east, south, west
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
                if (Lands.of(d, Lands.Interest.valueOf(category), all.get(i), goals)) {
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
                Announcements settings = ModSettings.get().announcements;
                Map<String, String> land = Lands.facts(d, to);
                land.put(Parts.ARRIVAL, Lands.arrival(d, to));
                Map<String, String> parts = new HashMap<String, String>();
                parts.put(Parts.WHAT, settings.compose(Announcements.MAP + "." + Lands.kind(d, to), land));
                parts.put(Parts.WAY, Lands.whereabouts(d, here, to));
                String said = settings.compose(Parts.AFAR, parts);
                return said != null ? said : Units.name(d, d.entities.entity(to));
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
            FactNodes.give(vt, Announcements.MAP + "." + Parts.MAP_HERO, new FactNodes.Facts() {
                @Override
                public Map<String, String> of(String readout) {
                    return Lands.hero(d, hero, readout);
                }
            }, null, Parts.MAP_HERO);
            vt.sections = new Supplier<Map<String, List<String>>>() {
                @Override
                public Map<String, List<String>> get() {
                    Map<String, List<String>> out = Units.sections(d, hero,
                            com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode.overland);
                    out.put(Parts.ROUTES, Lands.route(d, Arrays.asList(hero.id)));
                    return out;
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
        for (final Party party : Party.all(d.entities)) {
            if (party.members.size() > 1) { // the game takes a party of one for its hero
                b.addItem(ControlId.structural(CompositeKey.of("party", party.id().toString())), party(d, party));
            }
        }
        b.popContext();
    }

    // A party has commands of its own, to disband or patrol: Enter goes to them, as a click on its coins selects it.
    private NodeVtable party(final LegacyViewDependencies d, final Party party) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        FactNodes.give(vt, Announcements.MAP + "." + Parts.MAP_HERO, new FactNodes.Facts() {
            @Override
            public Map<String, String> of(String readout) {
                return Lands.party(d, party);
            }
        }, null, Parts.MAP_HERO);
        vt.sections = new Supplier<Map<String, List<String>>>() {
            @Override
            public Map<String, List<String>> get() {
                Map<String, List<String>> out = new HashMap<String, List<String>>();
                out.put(Parts.ROUTES, Lands.route(d, party.members));
                return out;
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                UISelectionState.any(d.entities).selectEntity(party.id());
                d.api.stopTime();
                partyTaken = party.id();
            }
        };
        return vt;
    }

    private EID partyTaken; // selected, its commands not in the bar yet
    private EID partyInHand;
    private EID partyAt;

    private void parties(LegacyViewDependencies d, UISelectionState s) {
        EID now = s.selectedEntity();
        boolean party = now != null && Party.byId(d.entities, now) != null;
        partyInHand = party ? now : null;
        if (party) {
            java.util.Iterator<EID> members = Party.byId(d.entities, now).members.iterator();
            OverlandTile at = members.hasNext() ? OverlandTile.best(d.entities, members.next()) : null;
            partyAt = at == null ? null : at.id();
        }
        if (partyTaken != null) {
            AbilityBar bar = part("abilityBar");
            if (!partyTaken.equals(now)) {
                partyTaken = null;
            } else if (now.equals(Game.field(bar, AbilityBar.class, "showing"))
                    && Game.<Array<?>>field(bar, AbilityBar.class, "buttons").size > 0) {
                partyTaken = null;
                nav.focusStop(AbilityNodes.STOP);
            }
        } else if (party && onMap() && s.getSelectedAction() == null) {
            go(d, here); // back on the land, or the command given: what can be done is the land's again
        }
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
        if (chapterEnd(d) != null) {
            b.addLabel(ControlId.structural("chapter_end"), new Supplier<String>() {
                @Override
                public String get() {
                    return chapterEnd(d);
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
                out.add(Lands.amount(d, e.getKey(), n));
            }
        }
        return out.isEmpty() ? null : Actors.join(out);
    }

    // The other half of the game's resource card, "At Chapter's End: 3 Ingots (+2)": what will be owned if the
    // stations are held, without what there will be none of.
    private static String chapterEnd(LegacyViewDependencies d) {
        if (!d.entities.hasAny(CampaignResources.class)
                || GameSettings.getScenarioGameType(d.entities) == GameType.DUNGEON) {
            return null;
        }
        CampaignResources resources = CampaignResources.in(d.entities);
        int[] more = resources.getPotentialResources();
        List<String> out = new ArrayList<String>();
        for (ResourceType type : ResourceType.values()) {
            int gain = more[type.ordinal()];
            int n = resources.value(type) + gain;
            if (type.consumable && type != ResourceType.legacyPoints && n != 0) {
                out.add(gain == 0 ? Lands.amount(d, type, n)
                        : Loc.get("ui", "overland.gain", "what", Lands.amount(d, type, n), "n", gain));
            }
        }
        return out.isEmpty() ? null : Loc.get("ui", "overland.chapter_end", "when",
                Actors.clean(d.gameStrings.ui("intervalLabors.resourcesHeaderAtChapterEnd")), "what", Actors.join(out));
    }
}
