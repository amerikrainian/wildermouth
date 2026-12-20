package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.math.Vector2;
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
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.Game;
import wm.module.world.Lands;
import wm.module.world.Units;
import wm.module.world.VirtualPad;

/**
 * The campaign's map. The arrows step from a land to the one lying that way,
 * or onto the river or range between them where a bridge or pass could go, as
 * the game's gamepad does; standing on a land selects it, so the next stop is
 * what can be done there. Then every land worth a visit, the heroes, and the
 * calendar with its goals, countdowns and stores.
 */
public final class OverlandScreen extends AccessScreen {
    private static final Object MAP = "map";
    private static final GraphDir[] DIRS = {GraphDir.UP, GraphDir.DOWN, GraphDir.LEFT, GraphDir.RIGHT};
    private static final Vector2[] WAYS = {new Vector2(0, 1), new Vector2(0, -1), new Vector2(-1, 0),
            new Vector2(1, 0)};

    private final GraphNavigator nav;
    private final VirtualPad pad;
    private final AbilityNodes abilities;
    private EID here;

    public OverlandScreen(GraphNavigator nav, VirtualPad pad) {
        this.nav = nav;
        this.pad = pad;
        this.abilities = new AbilityNodes(nav);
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
        map(b, d);
        abilities.emit(b, d, OverlandScreen.<AbilityBar>part("abilityBar"), new AbilityNodes.Chosen() {
            @Override
            public void chosen(UISelectionState selection) {
                nav.focusNode(landId(here), true);
            }
        }, landId(here));
        places(b, d);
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
        Set<EID> declared = new HashSet<EID>();
        declared.add(here);
        for (int i = 0; i < WAYS.length; i++) {
            EID next = Lands.toward(d, here, WAYS[i]);
            if (next == null) {
                continue;
            }
            if (declared.add(next)) {
                b.addNode(landId(next), land(d, next));
            }
            b.connect(landId(here), DIRS[i], landId(next));
        }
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
        vt.announcements = Arrays.asList(line);
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Lands.details(d, id);
            }
        };
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                if (!id.equals(here)) {
                    go(d, id);
                }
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

    // ---- every land worth a visit ----

    private void places(GraphBuilder b, final LegacyViewDependencies d) {
        List<OverlandTile> lands = new ArrayList<OverlandTile>();
        Array<OverlandTile> all = OverlandTile.allInPlay(d.entities);
        final Set<EID> goals = Lands.goals(d).keySet();
        for (int i = 0; i < all.size; i++) {
            if (Lands.noteworthy(all.get(i)) || goals.contains(all.get(i).id())) {
                lands.add(all.get(i));
            }
        }
        if (lands.isEmpty()) {
            return;
        }
        OverlandTile from = OverlandTile.best(d.entities, here);
        final Vector2 at = from == null ? new Vector2() : from.nodeLocation;
        Collections.sort(lands, new Comparator<OverlandTile>() {
            @Override
            public int compare(OverlandTile a, OverlandTile c) {
                // Goals first, then the nearest.
                int byGoal = Boolean.compare(goals.contains(c.id()), goals.contains(a.id()));
                return byGoal != 0 ? byGoal
                        : Float.compare(a.nodeLocation.dst2(at), c.nodeLocation.dst2(at));
            }
        });
        b.beginStop("places");
        b.pushContext(Loc.get("ui", "overland.places"));
        for (OverlandTile tile : lands) {
            final EID id = tile.id();
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                @Override
                public String get() {
                    return Lands.line(d, id);
                }
            }, AnnouncementKinds.LABEL));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Lands.details(d, id);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    go(d, id);
                    nav.focusNode(landId(id), true, true);
                }
            };
            b.addItem(ControlId.structural(CompositeKey.of("place", id.toString())), vt);
        }
        b.popContext();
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
                        go(d, at.id());
                        nav.focusNode(landId(at.id()), true, true);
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
                        return Actors.ownText(OverlandScreen.<Actor>part("currentTimeLabel"));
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
