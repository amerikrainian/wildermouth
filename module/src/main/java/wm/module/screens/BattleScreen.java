package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.AbilityBar;
import com.worldwalkergames.legacy.game.common.ui.UnitPortraits;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.Turns;
import com.worldwalkergames.legacy.game.mission.ui.MissionHud;
import com.worldwalkergames.legacy.game.mission.ui.MissionScreen;
import com.worldwalkergames.legacy.game.mission.ui.PortraitCard;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.ui.Screen;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;

import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphDir;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.PointCycle;
import wm.core.nav.QuickLists;
import wm.core.nav.Scanner;
import wm.core.settings.Announcements;
import wm.module.Game;
import wm.module.Lists;
import wm.module.sound.BoardSounds;
import wm.module.settings.Parts;
import wm.module.world.Board;
import wm.module.world.Foresight;
import wm.module.world.Ranges;
import wm.module.world.Tiles;
import wm.module.world.Units;
import wm.module.world.VirtualPad;

/**
 * A mission. The board is one Tab-stop whose arrows walk the map a tile at a
 * time, up being up on the screen; the abilities of the hero in hand and
 * the turn's own controls are the others. Units and whatever else is worth
 * going to are points of interest, stepped through by keys of their own. The focused tile is the
 * cursor of the mod's {@link VirtualPad}, so Enter there is the game's own
 * action: select, move, attack or choose the target.
 */
public final class BattleScreen extends AccessScreen implements PointsScreen {
    private static final Object BOARD = "board";
    // Steps to the tiles around, by screen direction: the map's x runs right to left.
    private static final int[][] AROUND = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};
    private static final GraphDir[] DIRS = {GraphDir.UP, GraphDir.DOWN, GraphDir.LEFT, GraphDir.RIGHT};

    private final GraphNavigator nav;
    private final VirtualPad pad;
    private final AbilityNodes abilities;
    private final Retreat retreat;
    private final BoardSounds sounds;
    // The tile last given to or taken from the pad: a cursor elsewhere is one the game moved.
    private int x;
    private int y;

    public BattleScreen(GraphNavigator nav, VirtualPad pad, QuickLists lists, BoardSounds sounds) {
        this.nav = nav;
        this.pad = pad;
        this.sounds = sounds;
        this.abilities = new AbilityNodes(nav);
        this.retreat = new Retreat(nav);
        this.points = scanner(lists);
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
    public boolean waitsBeneath() {
        return true;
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
        followAim(d, board);
        board(b, d, board);
        MissionHud hud = hud();
        final LegacyViewDependencies deps = d;
        abilities.emit(b, d, Game.<AbilityBar>field(hud, MissionHud.class, "abilityBar"),
                new AbilityNodes.Chosen() {
                    @Override
                    public void chosen(UISelectionState selection) {
                        aim(deps);
                    }
                }, tileId(x, y));
        turn(b, d, hud);
    }

    /** Every frame the mission is up, whatever has the focus. */
    public void tick() {
        retreat.tick(mission(), hud());
    }

    public void dispose() {
        retreat.detach();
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
        vt.speaksOwnPosition = true;
        vt.subject = new Supplier<Object>() {
            @Override
            public Object get() {
                return Board.of(d).subject(tx, ty);
            }
        };
        // Tab back to the board lands on the cursor.
        vt.selected = new java.util.function.BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return tx == x && ty == y;
            }
        };
        final String kind = Tiles.kind(Board.of(d), tx, ty);
        final String readout = Tiles.readout(kind);
        final Announcements settings = wm.module.settings.ModSettings.get().announcements;
        vt.readout = readout;
        vt.announcements = new ArrayList<NodeAnnouncement>();
        for (final String part : settings.parts(readout)) {
            boolean foresight = Parts.FORESEEN.contains(part);
            NodeAnnouncement said = new NodeAnnouncement(new Supplier<String>() {
                @Override
                public String get() {
                    return fact(d, tx, ty, readout, part);
                }
            }, !Parts.AIM.equals(part) && !Parts.COORDS.equals(part), part);
            // Live: a hero arriving or a foe falling is said where the cursor stands, whole. The forecast is
            // worked out over the frames after the cursor arrives, and what goes with it, and is a line of its own.
            said.liveGroup = !said.live ? null : foresight ? "foresight" : "tile";
            vt.announcements.add(said);
        }
        vt.announcements.add(new NodeAnnouncement(new Supplier<String>() {
            @Override
            public String get() {
                return Tiles.unheard(d, tx, ty, foreseen(d, tx, ty, readout));
            }
        }));
        vt.buffer = kind;
        vt.head = new Supplier<java.util.Map<String, String>>() {
            @Override
            public java.util.Map<String, String> get() {
                String page = Announcements.BUFFERS + "." + kind;
                java.util.Map<String, String> head = new java.util.HashMap<String, String>(Tiles.facts(d, tx, ty, page));
                head.putAll(foreseen(d, tx, ty, page));
                head.remove(Parts.COVER); // the tooltip's own words for it are among the sections
                return head;
            }
        };
        vt.sections = new Supplier<java.util.Map<String, List<String>>>() {
            @Override
            public java.util.Map<String, List<String>> get() {
                return Tiles.sections(d, tx, ty);
            }
        };
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                x = tx;
                y = ty;
                arrived = wm.contracts.Dispatcher.frameCount();
                pad.moveTo(tx, ty);
                sounds.tile(d, tx, ty);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (Foresight.outOfReach(d, tx, ty)) {
                    nav.say(Loc.get("ui", "board.out_of_range")); // the game only marks it red
                }
                pad.press();
            }
        };
        // The row's first and last column, as in other boards: the leftmost on screen is the map's highest x.
        vt.onEdge = new NodeVtable.Edge() {
            @Override
            public void edge(boolean first) {
                Board board = Board.of(d);
                goTo(new Board.Spot(first ? board.rightmostX() : board.leftmostX(), ty));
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

    // When the cursor came to its tile. The game marks the tiles for it a frame or two after.
    private long arrived;
    private static final int MARKED_FRAMES = 3;

    // What is foreseen is of the tile the cursor is on alone.
    private String fact(LegacyViewDependencies d, int tx, int ty, String id, String part) {
        if (!Parts.FORESEEN.contains(part)) {
            return Tiles.facts(d, tx, ty, id).get(part);
        }
        if (tx != pad.x() || ty != pad.y() || wm.contracts.Dispatcher.frameCount() - arrived < MARKED_FRAMES) {
            return null;
        }
        String how = wm.module.settings.ModSettings.get().announcements.chosen(id, part);
        if (Parts.FLANK.equals(part)) {
            return Foresight.flanks(d, tx, ty);
        }
        if (Parts.REACH.equals(part)) {
            return Foresight.reach(d, tx, ty, Parts.COUNT.equals(how));
        }
        if (Parts.WALLING_CHANGE.equals(part)) {
            return Foresight.walling(d, tx, ty);
        }
        return staleForecast(d) ? null
                : Foresight.forecast(d, tx, ty, Board.of(d).subject(tx, ty), Parts.CHANCE.equals(how));
    }

    private java.util.Map<String, String> foreseen(LegacyViewDependencies d, int tx, int ty, String id) {
        java.util.Map<String, String> out = new java.util.HashMap<String, String>();
        for (String part : Parts.FORESEEN) {
            out.put(part, fact(d, tx, ty, id, part));
        }
        return out;
    }

    private static void sheet(LegacyViewDependencies d, Entity unit) {
        if (unit != null && CharacterSheetPopup.canView(d, unit)) {
            d.popUpManager.pushFront(new CharacterSheetPopup(d, unit, null, CharacterSheetPopup.Mode.inGame), false);
        }
    }

    // ---- points of interest ----

    private final PointCycle.Source<Board.Spot> source = new PointCycle.Source<Board.Spot>() {
        @Override
        public List<String> categories() {
            List<String> out = new ArrayList<String>();
            for (Board.Interest what : Board.Interest.values()) {
                out.add(what.name());
            }
            return out;
        }

        @Override
        public List<Board.Spot> points(String category) {
            Board.Interest what = Board.Interest.valueOf(category);
            LegacyViewDependencies d = mission();
            if (what != Board.Interest.enemies && what != Board.Interest.heroes) {
                return Board.of(d).points(what);
            }
            List<Board.Spot> out = new ArrayList<Board.Spot>();
            for (Entity e : shown(d, what == Board.Interest.heroes)) {
                MapLocation at = MapLocation.any(e);
                if (at != null) {
                    out.add(Board.of(d).spot(at));
                }
            }
            return out;
        }

        @Override
        public double distance(Board.Spot a, Board.Spot b) {
            return Math.hypot(a.x - b.x, a.y - b.y);
        }

        @Override
        public List<String> kinds(String category, Board.Spot at) {
            return Board.of(mission()).kinds(Board.Interest.valueOf(category), at);
        }

        @Override
        public List<String> names(String category, Board.Spot at) {
            Entity hero = category.equals(Board.Interest.heroes.name()) ? Board.of(mission()).unit(at.x, at.y) : null;
            return hero == null ? kinds(category, at) : Arrays.asList(Units.name(mission(), hero));
        }
    };
    private final Scanner<Board.Spot> points;

    private Scanner<Board.Spot> scanner(QuickLists lists) {
        return new Scanner<Board.Spot>(source, lists, Lists.MISSION, nav) {
            @Override
            protected Board.Spot here() {
                return new Board.Spot(x, y);
            }

            @Override
            protected boolean snap() {
                return wm.module.settings.ModSettings.get().snapToPoints.get();
            }

            @Override
            protected void go(Board.Spot to, Board.Spot from, String ahead) {
                BattleScreen.this.go(to.x, to.y, ahead);
            }

            @Override
            protected String afar(Board.Spot here, Board.Spot to) {
                return Tiles.fromAfar(mission(), here, to);
            }

            @Override
            protected void stepped(Board.Spot to) {
                LegacyViewDependencies d = mission();
                scanned = to;
                scannedOne = Board.of(d).subject(to.x, to.y);
                scannedIn = d.entities;
            }

            @Override
            protected String name(String category) {
                boolean sources = Board.Interest.targets.name().equals(category)
                        && Board.of(mission()).choosingSource();
                return Loc.get("ui", "battle.points." + (sources ? "sources" : category));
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

    private void goTo(Board.Spot to) {
        if (to != null) {
            go(to.x, to.y);
        }
    }

    // The ability last seen aimed, and whether at its source: one newly in hand makes its targets the points
    // to step through, and one whose source has just been picked goes on to the nearest target from there.
    private String aimed;
    private boolean aimedSource;

    private void followAim(LegacyViewDependencies d, Board board) {
        UISelectionState s = UISelectionState.any(d.entities);
        List<int[]> targets = s == null || s.getSelectedAction() == null ? new ArrayList<int[]>()
                : board.targets(x, y);
        String now = targets.isEmpty() ? null : s.getSelectedAction().getEffectId();
        boolean source = now != null && board.choosingSource();
        if (now != null && (!now.equals(aimed) || source != aimedSource)) {
            points.choose(Board.Interest.targets.name());
            if (now.equals(aimed) && aimedSource) {
                go(targets.get(0)[0], targets.get(0)[1]);
            }
        }
        aimed = now;
        aimedSource = source;
    }

    /** To the hero in hand, whose abilities are listed; with none, to the first who can still act. */
    public void goToHero() {
        LegacyViewDependencies d = mission();
        List<Entity> heroes = shown(d, true);
        Entity to = d.entities.entity(UISelectionState.in(d.entities).selectedEntity());
        if (!heroes.contains(to)) {
            to = null;
            for (Entity hero : heroes) {
                if (to == null && Status.of(hero).getStat(Stats.ACTIONS) > 0) {
                    to = hero;
                }
            }
        }
        MapLocation at = to == null ? null : MapLocation.any(to);
        if (at != null) {
            goTo(Board.of(d).spot(at));
        }
    }

    /** S: what stands beside the cursor's tile. */
    public void around() {
        String said = Tiles.around(mission(), x, y);
        if (said != null) {
            nav.say(said);
        }
    }

    // ---- what a key tells ----

    // The point the scanner or a quick list last came to, and who or what was on it, followed as it moves.
    private Board.Spot scanned;
    private Entity scannedOne;
    private Object scannedIn; // the mission it was in

    // Null once it has fallen or the game has taken it off the map. One out of sight stays, as last seen, while the
    // game draws it there.
    private Entity target(LegacyViewDependencies d) {
        Entity now = scannedOne == null || scannedIn != d.entities ? null : d.entities.entity(scannedOne.id);
        return now == null || now.contains(com.worldwalkergames.legacy.game.model.Individual.class)
                && !Units.present(now) ? null : now;
    }

    private Board.Spot targetSpot(LegacyViewDependencies d) {
        if (scannedIn != d.entities || scannedOne == null) {
            return scannedIn != d.entities ? null : scanned;
        }
        Entity now = target(d);
        MapLocation at = now == null ? null : MapLocation.any(now);
        return at == null ? null : Board.of(d).spot(at);
    }

    /** Shift+Enter: the way the move in hand goes to the cursor's tile, and what comes of standing there. */
    public void path() {
        LegacyViewDependencies d = mission();
        List<String> said = new ArrayList<String>();
        for (String part : new String[] {Foresight.path(d, x, y), Foresight.flanks(d, x, y),
                Foresight.reach(d, x, y, false), Foresight.walling(d, x, y)}) {
            if (part != null) {
                said.add(part);
            }
        }
        tell(said.isEmpty() ? null : Actors.join(said));
    }

    /** W, and with Ctrl of the scanner's tile: the foes who can come there, as the game colours it, the nearest first. */
    public void inRange(boolean ofTarget) {
        LegacyViewDependencies d = mission();
        Board.Spot at = ofTarget ? targetSpot(d) : new Board.Spot(x, y);
        if (at == null) {
            return;
        }
        List<String> names = new ArrayList<String>();
        for (Entity foe : nearest(d, Ranges.over(d, at.x, at.y), at)) {
            names.add(Actors.clean(d.gameStrings.shortName(d.entities, foe)));
        }
        List<String> said = new ArrayList<String>();
        for (String name : new java.util.LinkedHashSet<String>(names)) {
            int n = java.util.Collections.frequency(names, name);
            said.add(n == 1 ? name : Loc.get("ui", "cards.count", "who", name, "n", n));
        }
        tell(said.isEmpty() ? null : Actors.join(said));
    }

    private List<Entity> nearest(LegacyViewDependencies d, List<Entity> units, final Board.Spot to) {
        final Board board = Board.of(d);
        List<Entity> all = new ArrayList<Entity>();
        for (Entity e : units) {
            if (MapLocation.any(e) != null) {
                all.add(e);
            }
        }
        java.util.Collections.sort(all, new java.util.Comparator<Entity>() {
            @Override
            public int compare(Entity a, Entity b) {
                return Double.compare(source.distance(to, board.spot(MapLocation.of(a))),
                        source.distance(to, board.spot(MapLocation.of(b))));
            }
        });
        return all;
    }

    private void tell(String line) {
        if (line != null) {
            nav.say(line);
        }
    }

    private static Entity inHand(LegacyViewDependencies d) {
        return d.entities.entity(UISelectionState.in(d.entities).selectedEntity());
    }

    /** H and D: of what the cursor is on; off the board, of the hero in hand; with Ctrl, of what the scanner is on. */
    public void glance(String id, boolean ofTarget) {
        LegacyViewDependencies d = mission();
        Entity of = ofTarget ? target(d) : onBoard() ? Board.of(d).subject(x, y) : inHand(d);
        tell(of == null ? null : Units.glance(d, of, id, null));
    }

    /** A: what the hero in hand can still do; with everyone, each of them. */
    public void actions(boolean everyone) {
        LegacyViewDependencies d = mission();
        List<String> said = new ArrayList<String>();
        for (Entity hero : everyone ? shown(d, true) : java.util.Collections.singletonList(inHand(d))) {
            String line = hero == null || !Units.mine(d, hero) ? null : Units.glance(d, hero, Parts.GLANCE_ACTIONS, null);
            if (line != null) {
                said.add(line);
            }
        }
        tell(said.isEmpty() ? null : String.join("; ", said));
    }

    /** V and B: the foes in sight or the heroes, the nearest to the cursor first. */
    public void roster(boolean heroes) {
        LegacyViewDependencies d = mission();
        Board.Spot here = new Board.Spot(x, y);
        List<String> said = new ArrayList<String>();
        for (Entity e : nearest(d, shown(d, heroes), here)) {
            String line = Units.glance(d, e, heroes ? Parts.GLANCE_HEROES : Parts.GLANCE_ENEMIES, here);
            if (line != null) {
                said.add(line);
            }
        }
        tell(said.isEmpty() ? null : String.join("; ", said));
    }

    // ---- skipping ----

    /** Whether the arrows walk the board now. */
    public boolean walking() {
        return nav.screen() == this && onBoard();
    }

    /** On past the tiles that read as this one does, to the first that differs, or to the edge. */
    public void skip(GraphDir dir) {
        int[] by = AROUND[Arrays.asList(DIRS).indexOf(dir)];
        Board board = Board.of(mission());
        String same = Tiles.reading(mission(), x, y);
        int tx = x;
        int ty = y;
        while (board.contains(tx + by[0], ty + by[1])) {
            tx += by[0];
            ty += by[1];
            if (!same.equals(Tiles.reading(mission(), tx, ty))) {
                break;
            }
        }
        if (tx != x || ty != y) {
            go(tx, ty);
        }
    }

    // A jump lands before the game has turned from the last target: its forecast is not this tile's.
    // Two tiles of one target keep the one forecast, so it is waited out only briefly.
    private static final int FORECAST_FRAMES = 10;
    private Object leftForecast;
    private long leftAt;

    private boolean staleForecast(LegacyViewDependencies d) {
        return leftForecast != null && Board.outcome(d) == leftForecast
                && wm.contracts.Dispatcher.frameCount() - leftAt < FORECAST_FRAMES;
    }

    private void go(int tx, int ty) {
        go(tx, ty, null);
    }

    private void go(int tx, int ty, String ahead) {
        leftForecast = Board.outcome(mission());
        leftAt = wm.contracts.Dispatcher.frameCount();
        x = tx;
        y = ty;
        pad.moveTo(tx, ty);
        nav.focusNode(tileId(tx, ty), true, true, ahead);
    }

    // An ability that wants a tile takes the player to the board, on its nearest target.
    private void aim(LegacyViewDependencies d) {
        List<int[]> targets = Board.of(d).targets(x, y);
        if (targets.isEmpty()) {
            nav.focusNode(tileId(x, y), true);
        } else {
            go(targets.get(0)[0], targets.get(0)[1]);
        }
    }

    // ---- units ----

    /** The units whose portraits the game shows, heroes or enemies, in its order. */
    public static List<Entity> shown(LegacyViewDependencies d, boolean heroes) {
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
                b.addItem(ControlId.referenced(goal, CompositeKey.of("goal", goal.objectiveId)),
                        OverlandScreen.goal(d, goal));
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
        Actor console = Game.field(hud, MissionHud.class, "gameConsole");
        Blocks.Item chat = !d.api.isMultiplayer() || console == null ? null
                : Blocks.chat((com.worldwalkergames.legacy.ui.console.Console) console);
        if (chat != null) {
            new ActorNodes(b, "chat").emit(chat);
        }
    }
}
