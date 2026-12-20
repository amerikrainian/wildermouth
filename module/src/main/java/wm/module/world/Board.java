package wm.module.world;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.action.ActionOutcomeSummary;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.mission.model.Door;
import com.worldwalkergames.legacy.game.mission.model.Hazard;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.MissionMap;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.mission.model.TerrainTile;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.loc.Loc;
import wm.module.screens.Actors;

/** A mission's tiles in words, from the map, what stands on it and the action being aimed. */
public final class Board {
    private final LegacyViewDependencies d;
    private final MissionMap map;
    private final MissionMap.Bounds bounds;

    private Board(LegacyViewDependencies d, MissionMap map) {
        this.d = d;
        this.map = map;
        this.bounds = map.getFloorBounds();
    }

    /** Null while the mission is being set up. */
    public static Board of(LegacyViewDependencies d) {
        MissionMap map = MissionMap.any(d.entities);
        return map == null ? null : new Board(d, map);
    }

    public boolean contains(int x, int y) {
        return x >= bounds.minX && x <= bounds.maxX && y >= bounds.minY && y <= bounds.maxY;
    }

    /** "4 7": column from the left of the screen, row from the bottom, one-based; the map's x runs leftwards. */
    public String coords(int x, int y) {
        return Loc.get("ui", "board.coords", "x", bounds.maxX - x + 1, "y", y - bounds.minY + 1);
    }

    /** In sight now. */
    public boolean seen(int x, int y) {
        TerrainTile tile = map.getTile(x, y);
        return tile != null && tile.isVisible;
    }

    /** In sight now or before: the game goes on drawing what it knows stands there. */
    public boolean known(int x, int y) {
        TerrainTile tile = map.getTile(x, y);
        return tile != null && !tile.extentsOnly;
    }

    /** The living unit on a tile, or null. */
    public Entity unit(int x, int y) {
        Array<Entity> here = map.getPhysicallyPresentEntities(x, y, Individual.class);
        for (int i = 0; i < here.size; i++) {
            if (Units.present(here.get(i))) {
                return here.get(i);
            }
        }
        return null;
    }

    private Entity standing(int x, int y, Class<? extends com.worldwalkergames.engine.Component> kind) {
        Array<Entity> here = map.getPhysicallyPresentEntities(x, y, kind);
        return here.size == 0 ? null : here.first();
    }

    // An open door stands on no tile, but keeps the ones it fills when shut.
    private Entity door(int x, int y) {
        for (Door door : Door.all(d.entities)) {
            for (int i = 0; i < door.interior.size; i++) {
                if (door.interior.get(i).x == x && door.interior.get(i).y == y) {
                    return door.entity();
                }
            }
        }
        return null;
    }

    /** What the tile's unit, else its door or scenery, is: whose tooltip and sheet it has. */
    public Entity subject(int x, int y) {
        if (!known(x, y)) {
            return shownUnexplored(x, y);
        }
        Entity e = unit(x, y);
        e = e != null ? e : door(x, y);
        return e != null ? e : standing(x, y, StaticScenery.class);
    }

    // The map draws these from the start, whether or not anyone has been near.
    private static boolean alwaysShown(Status status) {
        return status.hasAspect(REWARD_TIMER) || status.hasAspect("missionAlwaysVisible");
    }

    private Entity shownUnexplored(int x, int y) {
        for (Status status : d.entities.components(Status.class)) {
            MapLocation at = alwaysShown(status) ? MapLocation.any(status) : null;
            if (at != null && at.has(x, y)) {
                return at.entity();
            }
        }
        return null;
    }

    /** What is on the tile; null for bare floor. */
    public String contents(int x, int y) {
        if (!known(x, y)) {
            String ground = Loc.get("ui", map.getTile(x, y) == null ? "board.nothing" : "board.unseen");
            Entity shown = shownUnexplored(x, y);
            return shown == null ? ground : Actors.join(java.util.Arrays.asList(Units.name(d, shown), ground));
        }
        List<String> parts = new ArrayList<String>();
        contents(parts, x, y);
        if (!seen(x, y)) {
            parts.add(Loc.get("ui", "board.out_of_sight"));
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private void contents(List<String> parts, int x, int y) {
        Entity unit = unit(x, y);
        if (unit != null) {
            parts.add(Units.line(d, unit));
        }
        Entity door = door(x, y);
        if (door != null) {
            parts.add(Loc.get("ui", Door.of(door).open ? "board.door_open" : "board.door_closed"));
        }
        Entity scenery = standing(x, y, StaticScenery.class);
        if (scenery != null && door == null && named(scenery)) {
            parts.add(Units.name(d, scenery));
        }
        Entity hazard = standing(x, y, Hazard.class);
        if (hazard != null) {
            parts.add(Units.name(d, hazard));
        }
        TerrainTile tile = map.getTile(x, y);
        if (parts.isEmpty() && !tile.walkable()) {
            switch (tile.type) {
                case WALL:
                case SCENERY_WALL:
                case PIT_WALL:
                    parts.add(Loc.get("ui", "board.wall"));
                    break;
                case FENCE:
                case SCENERY_FENCE:
                    parts.add(Loc.get("ui", "board.fence"));
                    break;
                case PIT:
                    parts.add(Loc.get("ui", "board.pit"));
                    break;
                default:
                    parts.add(Loc.get("ui", "board.blocked"));
            }
        }
        while (parts.remove(null)) {
            continue;
        }
    }

    // Scenery the game would name on hover; walls and trim have no name but their asset's.
    private boolean named(Entity scenery) {
        Status status = Status.any(scenery);
        String name = Units.name(d, scenery);
        return status != null && !status.hasAspect("nonInteractive") && name != null
                && !name.equals(StaticScenery.of(scenery).sceneryId);
    }

    /** While a target is being chosen, whether the tile is one; else what moving there costs. */
    public String aim(int x, int y) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getSelectedAction();
        if (action == null) {
            return null;
        }
        if (action.effect.verb != Effect.Verb.MOVE) {
            return isTarget(selection.getChoosingTarget(), x, y) ? Loc.get("ui", "board.target") : null;
        }
        Entity mover = d.entities.entity(selection.selectedEntity());
        com.worldwalkergames.legacy.client.mission.PathfindingState paths = mover == null ? null
                : mover.anyComponent(com.worldwalkergames.legacy.client.mission.PathfindingState.class);
        MapLocation from = mover == null ? null : MapLocation.any(mover);
        if (paths == null || from == null || from.has(x, y) || !paths.hasPath(x, y)
                || !map.locationIsLegalToEndTurn(from, x, y, false)) {
            return null;
        }
        int cost = (int) Math.ceil(paths.getCost(x, y));
        int left = (int) Status.of(mover).getStat(Stats.ACTIONS);
        return cost <= 0 || cost > left ? null
                : Loc.get("ui", cost == 1 ? "board.move_one" : "board.move_all", "n", cost);
    }

    private boolean isTarget(PotentialAction.Target choosing, int x, int y) {
        if (choosing == null) {
            return false;
        }
        for (int i = 0; i < choosing.matches.size; i++) {
            Action.ActionTarget match = choosing.matches.get(i);
            MapLocation at = match.entityId == null ? null : MapLocation.byId(d.entities, match.entityId);
            if (at != null ? at.has(x, y) : match.tileX == x && match.tileY == y) {
                return true;
            }
        }
        return false;
    }

    /** The tiles of everything the action being aimed can hit, nearest to x y first. */
    public List<int[]> targets(final int x, final int y) {
        List<int[]> out = new ArrayList<int[]>();
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction.Target choosing = selection == null ? null : selection.getChoosingTarget();
        if (choosing == null || choosing.abilityTarget.type
                == com.worldwalkergames.legacy.game.model.effect.AbilityTarget.TargetType.PATH) {
            return out;
        }
        for (int i = 0; i < choosing.matches.size; i++) {
            Action.ActionTarget match = choosing.matches.get(i);
            MapLocation at = match.entityId == null ? null : MapLocation.byId(d.entities, match.entityId);
            out.add(at != null ? new int[] {at.x, at.y} : new int[] {match.tileX, match.tileY});
        }
        java.util.Collections.sort(out, new java.util.Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return Integer.compare(distance(a, x, y), distance(b, x, y));
            }
        });
        return out;
    }

    private static final String REWARD_TIMER = "rewardTimer";

    /** Somewhere worth going: what stands there, and the goal it serves if one does. */
    public static final class Landmark {
        public final Entity entity;
        public final int x;
        public final int y;
        public final String goal;

        Landmark(Entity entity, int x, int y, String goal) {
            this.entity = entity;
            this.x = x;
            this.y = y;
            this.goal = goal;
        }
    }

    /** What the game marks on the map for its goals, then rewards, then the hazards and doors in sight. */
    public List<Landmark> landmarks() {
        List<Landmark> out = new ArrayList<Landmark>();
        java.util.Set<Object> listed = new java.util.HashSet<Object>();
        for (Objective goal : Objective.all(d.entities)) {
            if (goal.type != GameType.MISSION || !(goal.visible || goal.feedbackVisibleAnyway)) {
                continue;
            }
            for (int i = 0; i < goal.feedback.size; i++) {
                Objective.Feedback mark = goal.feedback.get(i);
                Array<Action.ActionTarget> targets = mark.mission == null ? null : goal.targets.getAll(mark.role);
                for (int t = 0; targets != null && t < targets.size; t++) {
                    MapLocation at = MapLocation.byId(d.entities, targets.get(t).entityId);
                    Status status = at == null ? null : Status.any(at);
                    boolean gone = status != null && at.hasSibling(Individual.class) && !status.isAlive();
                    if (at != null && !gone && (!mark.onlyShowIfVisibleTerrain || known(at.x, at.y))
                            && listed.add(at.id())) {
                        out.add(new Landmark(at.entity(), at.x, at.y,
                                Actors.clean(d.gameStrings.objectiveName(d.entities, goal))));
                    }
                }
            }
        }
        // Rewards run out, and the map shows them from the start, explored or not.
        for (Status status : d.entities.components(Status.class)) {
            MapLocation at = alwaysShown(status) ? MapLocation.any(status) : null;
            if (at != null && listed.add(at.id())) {
                out.add(new Landmark(at.entity(), at.x, at.y, null));
            }
        }
        add(out, listed, Hazard.class);
        add(out, listed, Door.class);
        return out;
    }

    private void add(List<Landmark> out, java.util.Set<Object> listed,
            Class<? extends com.worldwalkergames.engine.Component> kind) {
        for (com.worldwalkergames.engine.Component c : d.entities.components(kind)) {
            MapLocation at = MapLocation.any(c);
            if (at != null && known(at.x, at.y) && listed.add(at.id())) {
                out.add(new Landmark(at.entity(), at.x, at.y, null));
            }
        }
    }

    /** A landmark's line: its name (a door's state), the goal, where it is. */
    public String line(Landmark mark) {
        List<String> parts = new ArrayList<String>();
        Door door = Door.any(mark.entity.component(MapLocation.class));
        parts.add(door == null ? Units.name(d, mark.entity)
                : Loc.get("ui", door.open ? "board.door_open" : "board.door_closed"));
        parts.add(mark.goal);
        Status status = Status.any(mark.entity);
        if (status != null && status.hasAspect(REWARD_TIMER)) {
            int left = (int) status.getAspectInstance(REWARD_TIMER).value;
            parts.add(Loc.get("ui", left == 1 ? "board.turn_left" : "board.turns_left", "n", left));
        }
        parts.add(coords(mark.x, mark.y));
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }

    private static int distance(int[] at, int x, int y) {
        return (at[0] - x) * (at[0] - x) + (at[1] - y) * (at[1] - y);
    }

    /**
     * What the action being aimed would do, once the game has worked it out:
     * "72%, 2-3 damage", others it touches by name. Null before, and where
     * nothing is aimed.
     */
    public static String prediction(LegacyViewDependencies d, Entity aimedAt) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getHighestPriorityAction();
        ActionOutcomeSummary p = action == null ? null : action.prediction;
        if (p == null || !p.adequate || p.numberOfRuns <= 0 || action.effect.verb == Effect.Verb.MOVE) {
            return null;
        }
        List<String> parts = new ArrayList<String>();
        float chance = p.successfulRuns / p.numberOfRuns;
        if (action.effect.verb == Effect.Verb.ATTACK || chance < 1f) {
            parts.add((int) Math.floor(chance * 100) + "%");
        }
        for (ActionOutcomeSummary.EntityPrediction ep : p.entitySummaries.values()) {
            Entity e = d.entities.entity(ep.entityId);
            List<String> does = new ArrayList<String>();
            amount(does, d, "prediction.damage", ep.runsWithAnyDamage, ep.minDamage, ep.maxDamage);
            amount(does, d, "prediction.shred", ep.runsWithAnyShred, ep.minShred, ep.maxShred);
            amount(does, d, "prediction.wardingShred", ep.runsWithAnyWardingShred, ep.minWardingShred,
                    ep.maxWardingShred);
            if (e != null && !does.isEmpty()) {
                parts.add(e == aimedAt ? Actors.join(does)
                        : Loc.get("ui", "comic.says", "who", Units.name(d, e), "text", Actors.join(does)));
            }
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private static void amount(List<String> out, LegacyViewDependencies d, String key, float runs, float min,
            float max) {
        if (runs > 0) {
            out.add(Actors.clean(min == max ? d.gameStrings.ui(key + "Exact", number(max))
                    : d.gameStrings.ui(key + "Range", number(min), number(max))));
        }
    }

    private static String number(float v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(Math.round(v * 10) / 10f);
    }

    /** The map's own tooltip for what stands there, abilities and all, a line each. */
    public List<String> details(int x, int y) {
        List<String> out = new ArrayList<String>();
        Entity e = subject(x, y);
        if (e != null) {
            out.addAll(Units.tooltip(d, e,
                    com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode.mission));
        }
        // What stands beside it: cover, walls, whoever is adjacent.
        String[] sides = {"board.up", "board.right", "board.down", "board.left"};
        int[][] steps = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            int nx = x + steps[i][0];
            int ny = y + steps[i][1];
            List<String> beside = new ArrayList<String>();
            if (contains(nx, ny) && known(nx, ny)) {
                contents(beside, nx, ny);
            }
            if (!beside.isEmpty()) {
                out.add(Loc.get("ui", "comic.says", "who", Loc.get("ui", sides[i]), "text", Actors.join(beside)));
            }
        }
        return out;
    }
}
