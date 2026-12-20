package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.AbilityBar;
import com.worldwalkergames.legacy.game.common.ui.AbilityButton;
import com.worldwalkergames.legacy.game.common.ui.AbilityTooltip;
import com.worldwalkergames.legacy.game.common.ui.UnitPortraits;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.Turns;
import com.worldwalkergames.legacy.game.mission.ui.MissionHud;
import com.worldwalkergames.legacy.game.mission.ui.MissionScreen;
import com.worldwalkergames.legacy.game.mission.ui.PortraitCard;
import com.worldwalkergames.legacy.game.model.GameType;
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
import wm.module.world.Board;
import wm.module.world.Units;
import wm.module.world.VirtualPad;

/**
 * A mission. The board is one Tab-stop whose arrows walk the map a tile at a
 * time, up being up on the screen; the abilities of the hero in hand, the
 * units and the turn's own controls are the others. The focused tile is the
 * cursor of the mod's {@link VirtualPad}, so Enter there is the game's own
 * action: select, move, attack or choose the target.
 */
public final class BattleScreen extends AccessScreen {
    private static final Object BOARD = "board";
    // Steps to the tiles around, by screen direction: the map's x runs right to left.
    private static final int[][] AROUND = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};
    private static final GraphDir[] DIRS = {GraphDir.UP, GraphDir.DOWN, GraphDir.LEFT, GraphDir.RIGHT};

    private final GraphNavigator nav;
    private final VirtualPad pad;
    // The tile last given to or taken from the pad: a cursor elsewhere is one the game moved.
    private int x;
    private int y;

    public BattleScreen(GraphNavigator nav, VirtualPad pad) {
        this.nav = nav;
        this.pad = pad;
    }

    /** The running mission's dependencies, or null outside one. */
    public static LegacyViewDependencies mission() {
        Object content = Game.content();
        return content instanceof MissionScreen
                ? Game.<LegacyViewDependencies>field(content, Screen.class, "dependencies") : null;
    }

    private static MissionHud hud() {
        return Game.field(Game.content(), MissionScreen.class, "hud");
    }

    @Override
    public String key() {
        return "battle";
    }

    @Override
    public boolean isActive() {
        LegacyViewDependencies d = mission();
        return d != null && d.entities != null && Board.of(d) != null && pad.hasCursor()
                && UISelectionState.any(d.entities) != null;
    }

    @Override
    public Object occasion() {
        return Game.content();
    }

    @Override
    public int layer() {
        return 1;
    }

    /** The mission's place, as the game's top bar has it. */
    @Override
    public String screenName() {
        return Loc.get("ui", "screen.battle");
    }

    /** Letters and digits are the game's: abilities, end turn. */
    @Override
    public boolean allowsTypeahead() {
        return false;
    }

    @Override
    public Object initialFocusStop() {
        return BOARD;
    }

    @Override
    public void build(GraphBuilder b) {
        LegacyViewDependencies d = mission();
        Board board = Board.of(d);
        board(b, d, board);
        MissionHud hud = hud();
        abilities(b, d, Game.<AbilityBar>field(hud, MissionHud.class, "abilityBar"));
        units(b, d, Game.<UnitPortraits>field(hud, MissionHud.class, "unitPortraits"));
        turn(b, d, hud);
    }

    // ---- the board: the cursor's tile and the four around it, rebuilt as it moves ----

    private static ControlId tileId(int x, int y) {
        return ControlId.structural(CompositeKey.of("tile", x, y));
    }

    private void board(GraphBuilder b, LegacyViewDependencies d, Board board) {
        if (pad.x() != x || pad.y() != y) {
            x = pad.x();
            y = pad.y();
            if (onBoard()) {
                nav.focusNode(tileId(x, y), true);
            }
        }
        b.beginStop(BOARD);
        b.addNode(tileId(x, y), tile(d, x, y));
        for (int i = 0; i < AROUND.length; i++) {
            int nx = x + AROUND[i][0];
            int ny = y + AROUND[i][1];
            if (board.contains(nx, ny)) {
                b.addNode(tileId(nx, ny), tile(d, nx, ny));
                b.connect(tileId(x, y), DIRS[i], tileId(nx, ny));
            }
        }
    }

    private boolean onBoard() {
        ControlId id = nav.focusedId();
        return id != null && id.structuralKey instanceof CompositeKey
                && id.structuralKey.toString().startsWith(CompositeKey.of("tile", 0, 0).toString().substring(0, 4));
    }

    private NodeVtable tile(final LegacyViewDependencies d, final int tx, final int ty) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.speaksOwnPosition = true;
        // Tab back to the board lands on the cursor.
        vt.selected = new java.util.function.BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return tx == x && ty == y;
            }
        };
        NodeAnnouncement foresight = NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                // Worked out over the frames after the cursor arrives, for the tile it is on.
                return tx == pad.x() && ty == pad.y() ? Board.prediction(d, Board.of(d).unit(tx, ty)) : null;
            }
        }, AnnouncementKinds.VALUE);
        foresight.live = true;
        // Live: a hero arriving, a foe falling, a tile becoming a target is said where the cursor stands.
        NodeAnnouncement line = NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Board.of(d).line(tx, ty);
            }
        }, AnnouncementKinds.LABEL);
        line.live = true;
        vt.announcements = Arrays.asList(line, foresight);
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Board.of(d).details(tx, ty);
            }
        };
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                x = tx;
                y = ty;
                pad.moveTo(tx, ty);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                pad.press();
            }
        };
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                sheet(d, Board.of(d).unit(tx, ty));
            }
        };
        return vt;
    }

    private static void sheet(LegacyViewDependencies d, Entity unit) {
        if (unit != null && CharacterSheetPopup.canView(d, unit)) {
            d.popUpManager.pushFront(new CharacterSheetPopup(d, unit, null, CharacterSheetPopup.Mode.inGame), false);
        }
    }

    /** Step the cursor to the next or previous thing that can be aimed at, or the next enemy when nothing is. */
    public void cycle(int step) {
        LegacyViewDependencies d = mission();
        Board board = Board.of(d);
        List<int[]> tiles = board.targets(x, y);
        if (tiles.isEmpty()) {
            for (Entity e : shown(d, false)) {
                MapLocation at = MapLocation.any(e);
                if (at != null) {
                    tiles.add(new int[] {at.x, at.y});
                }
            }
        }
        if (tiles.isEmpty()) {
            return;
        }
        int here = -1;
        for (int i = 0; i < tiles.size(); i++) {
            if (tiles.get(i)[0] == x && tiles.get(i)[1] == y) {
                here = i;
            }
        }
        int next = here < 0 ? (step > 0 ? 0 : tiles.size() - 1) : Math.floorMod(here + step, tiles.size());
        go(tiles.get(next)[0], tiles.get(next)[1]);
    }

    private void go(int tx, int ty) {
        x = tx;
        y = ty;
        pad.moveTo(tx, ty);
        nav.focusNode(tileId(tx, ty), true, true);
    }

    // ---- the abilities of the hero in hand ----

    private void abilities(GraphBuilder b, final LegacyViewDependencies d, AbilityBar bar) {
        Array<AbilityButton> buttons = bar == null ? null : Game.<Array<AbilityButton>>field(bar, AbilityBar.class,
                "buttons");
        if (buttons == null || buttons.size == 0) {
            return;
        }
        b.beginStop("abilities");
        for (int i = 0; i < buttons.size; i++) {
            AbilityButton button = buttons.get(i);
            String id = button.getPotentialAction().getEffectId();
            b.addItem(ControlId.structural(CompositeKey.of("ability", id, i)), ability(d, button));
        }
    }

    private NodeVtable ability(final LegacyViewDependencies d, final AbilityButton button) {
        final PotentialAction action = button.getPotentialAction();
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        final Entity self = d.entities.entity(action.getFirstEntity(
                com.worldwalkergames.legacy.game.model.effect.Role.self));
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return abilityName(d, action);
                    }
                }, AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return self == null || action.effect.verb
                                != com.worldwalkergames.legacy.game.model.effect.Effect.Verb.ATTACK ? null
                                : Actors.clean(d.gameStrings.getAttackStats(d.entities, self, action.effect, null,
                                        false));
                    }
                }, AnnouncementKinds.VALUE),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        UISelectionState s = UISelectionState.any(d.entities);
                        return s != null && action.equals(s.getSelectedAction()) ? Loc.get("ui", "state.selected")
                                : null;
                    }
                }, AnnouncementKinds.SELECTED),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return button.isEnabled() ? null : Loc.get("ui", "state.unavailable");
                    }
                }, AnnouncementKinds.ENABLED));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                AbilityTooltip tip = new AbilityTooltip(d);
                tip.setTargetAction(action);
                return Actors.lines(tip);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                choose(d, button);
            }
        };
        return vt;
    }

    static String abilityName(LegacyViewDependencies d, PotentialAction action) {
        return Actors.clean(d.gameStrings.abilityLongName(action.effect, d.entities, action));
    }

    // The ability button's click; one that wants a tile next takes the player to the board, on the nearest.
    private void choose(LegacyViewDependencies d, AbilityButton button) {
        if (!button.isEnabled()) {
            return;
        }
        Actors.click(button);
        UISelectionState s = UISelectionState.any(d.entities);
        if (s == null || s.targetMode != UISelectionState.AbilityTargetMode.MAP) {
            return;
        }
        List<int[]> targets = Board.of(d).targets(x, y);
        if (targets.isEmpty()) {
            nav.focusNode(tileId(x, y), true);
        } else {
            go(targets.get(0)[0], targets.get(0)[1]);
        }
    }

    // ---- units: the heroes' row and the enemies in sight ----

    /** The units whose portraits the game shows, heroes or enemies, in its order. */
    static List<Entity> shown(LegacyViewDependencies d, boolean heroes) {
        List<Entity> out = new ArrayList<Entity>();
        UnitPortraits portraits = Game.field(hud(), MissionHud.class, "unitPortraits");
        if (portraits == null) {
            return out;
        }
        Array<PortraitCard> cards = Game.field(portraits, UnitPortraits.class, heroes ? "heroCards" : "enemyCards");
        for (int i = 0; i < cards.size; i++) {
            Entity e = d.entities.entity(cards.get(i).getEntityId());
            if (e != null && Units.present(e)) {
                out.add(e);
            }
        }
        return out;
    }

    private void units(GraphBuilder b, final LegacyViewDependencies d, UnitPortraits portraits) {
        b.beginStop("units");
        for (boolean heroes : new boolean[] {true, false}) {
            List<Entity> all = shown(d, heroes);
            if (all.isEmpty()) {
                continue;
            }
            b.pushContext(Loc.get("ui", heroes ? "battle.heroes" : "battle.enemies"));
            for (final Entity e : all) {
                final boolean mine = heroes;
                NodeVtable vt = new NodeVtable();
                vt.controlType = ControlTypes.TEXT;
                vt.subject = e;
                vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        MapLocation at = MapLocation.any(e);
                        List<String> parts = new ArrayList<String>();
                        parts.add(Units.line(d, e));
                        if (at != null) {
                            parts.add(Board.of(d).coords(at.x, at.y));
                        }
                        return Actors.join(parts);
                    }
                }, AnnouncementKinds.LABEL));
                vt.details = new Supplier<List<String>>() {
                    @Override
                    public List<String> get() {
                        MapLocation at = MapLocation.any(e);
                        return at == null ? new ArrayList<String>() : Board.of(d).details(at.x, at.y);
                    }
                };
                // To the unit on the board, taking a hero in hand on the way.
                vt.onActivate = new Runnable() {
                    @Override
                    public void run() {
                        if (mine) {
                            UISelectionState.in(d.entities).selectEntity(e.id);
                        }
                        MapLocation at = MapLocation.any(e);
                        if (at != null) {
                            go(at.x, at.y);
                        }
                    }
                };
                vt.onSecondary = new Runnable() {
                    @Override
                    public void run() {
                        sheet(d, e);
                    }
                };
                b.addItem(ControlId.referenced(e, CompositeKey.of("unit", e.id.toString())), vt);
            }
            b.popContext();
        }
        List<Board.Landmark> marks = Board.of(d).landmarks();
        if (!marks.isEmpty()) {
            b.pushContext(Loc.get("ui", "battle.landmarks"));
            for (final Board.Landmark mark : marks) {
                NodeVtable vt = new NodeVtable();
                vt.controlType = ControlTypes.TEXT;
                vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return Board.of(d).line(mark);
                    }
                }, AnnouncementKinds.LABEL));
                vt.details = new Supplier<List<String>>() {
                    @Override
                    public List<String> get() {
                        return Board.of(d).details(mark.x, mark.y);
                    }
                };
                vt.onActivate = new Runnable() {
                    @Override
                    public void run() {
                        go(mark.x, mark.y);
                    }
                };
                b.addItem(ControlId.referenced(mark.entity, CompositeKey.of("landmark", mark.entity.id.toString())),
                        vt);
            }
            b.popContext();
        }
    }

    // ---- the turn, the goals and the top bar ----

    private void turn(GraphBuilder b, final LegacyViewDependencies d, MissionHud hud) {
        b.beginStop("turn");
        final Turns turns = Turns.any(d.entities);
        if (turns != null) {
            b.addLabel(ControlId.structural("turn"), new Supplier<String>() {
                @Override
                public String get() {
                    return Actors.clean(d.gameStrings.ui("currentTurn", String.valueOf(turns.turnNumber)));
                }
            });
        }
        for (final Objective goal : Objective.all(d.entities)) {
            if (goal.type == GameType.MISSION && goal.visible) {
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
                b.addItem(ControlId.referenced(goal, CompositeKey.of("goal", goal.objectiveId)), vt);
            }
        }
        Actor undo = Game.field(hud, MissionHud.class, "undoButton");
        // The row of the top bar Undo stands in: End Turn, Calamities, Undo, Retreat, Menu.
        if (undo != null && undo.getParent() != null) {
            ActorNodes nodes = new ActorNodes(b, "topbar");
            for (List<Blocks.Item> row : Blocks.of(undo.getParent())) {
                List<Blocks.Item> controls = new ArrayList<Blocks.Item>();
                for (Blocks.Item item : row) {
                    if (item.control) {
                        controls.add(item);
                    }
                }
                if (!controls.isEmpty()) {
                    nodes.emit(Arrays.asList(controls));
                }
            }
        }
    }
}
