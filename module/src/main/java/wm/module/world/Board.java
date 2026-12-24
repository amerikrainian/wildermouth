package wm.module.world;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.action.ActionOutcomeSummary;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.mission.model.Door;
import com.worldwalkergames.legacy.game.mission.model.Hazard;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.MissionMap;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.mission.model.TerrainTile;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.GridMapBase;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.model.Region;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.loc.Loc;
import wm.module.screens.Actors;

/** A mission's tiles in words, from the map, what stands on it and the action being aimed. */
public final class Board {
    final LegacyViewDependencies d;
    final MissionMap map;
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

    /** The first column on screen, the left. */
    public int rightmostX() {
        return bounds.maxX;
    }

    /** The last column on screen, the right. */
    public int leftmostX() {
        return bounds.minX;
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

    Entity standing(int x, int y, Class<? extends com.worldwalkergames.engine.Component> kind) {
        Array<Entity> here = map.getPhysicallyPresentEntities(x, y, kind);
        return here.size == 0 ? null : here.first();
    }

    // The tiles a unit stands on as a box, {lowest x, lowest y, highest x, highest y}; null for one tile.
    private int[] box(Entity unit, boolean exploredOnly) {
        MapLocation at = MapLocation.any(unit);
        if (at == null || at.footprint == null || at.footprint.elements.size < 2) {
            return null;
        }
        int[] box = null;
        for (int i = 0; i < at.footprint.elements.size; i++) {
            int x = at.x + at.footprint.elements.get(i).dx;
            int y = at.y + at.footprint.elements.get(i).dy;
            if (exploredOnly && !known(x, y)) {
                continue;
            }
            box = box == null ? new int[] {x, y, x, y} : new int[] {Math.min(box[0], x), Math.min(box[1], y),
                    Math.max(box[2], x), Math.max(box[3], y)};
        }
        return box;
    }

    // "2x2": how wide and high a unit of several tiles is; null for one tile.
    private String size(Entity unit) {
        int[] box = box(unit, false);
        return box == null ? null
                : Loc.get("ui", "board.size", "w", box[2] - box[0] + 1, "h", box[3] - box[1] + 1);
    }

    /**
     * "22 17 to 23 18": the corners of a unit of several tiles, or the tiles
     * one by one where some of it stands on ground nobody has explored.
     */
    private String extent(Entity unit) {
        int[] box = box(unit, true);
        if (box == null) {
            return null;
        }
        MapLocation at = MapLocation.of(unit);
        List<String> tiles = new ArrayList<String>();
        for (int y = box[1]; y <= box[3]; y++) {
            for (int x = box[2]; x >= box[0]; x--) {
                if (at.has(x, y) && known(x, y)) {
                    tiles.add(coords(x, y));
                }
            }
        }
        boolean whole = tiles.size() > 1 && tiles.size() == (box[2] - box[0] + 1) * (box[3] - box[1] + 1);
        return whole ? Loc.get("ui", "board.extent", "from", coords(box[2], box[1]), "to", coords(box[0], box[3]))
                : Actors.join(tiles);
    }

    // An open door stands on no tile, but keeps the ones it fills when shut.
    Entity door(int x, int y) {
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

    Entity shownUnexplored(int x, int y) {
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
            List<String> far = new ArrayList<String>();
            if (shown != null && Units.name(d, shown) != null) {
                far.add(Units.name(d, shown));
            }
            far.add(ground);
            stakes(far, x, y);
            return Actors.join(far);
        }
        List<String> parts = new ArrayList<String>();
        contents(parts, x, y);
        stakes(parts, x, y);
        if (!seen(x, y)) {
            parts.add(Loc.get("ui", "board.out_of_sight"));
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private void contents(List<String> parts, int x, int y) {
        Entity unit = unit(x, y);
        if (unit != null) {
            parts.add(Units.line(d, unit, size(unit)));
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
        if (scenery != null && interfused(Status.any(scenery)) || hazard != null && interfused(Status.any(hazard))) {
            parts.add(Loc.get("ui", "board.interfused"));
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
        for (GridMapBase.RegionEntry ground : ground(x, y)) {
            String name = groundName(ground.region);
            if (!parts.contains(name)) { // a fire is a hazard and burns the ground under it
                parts.add(name);
            }
        }
        while (parts.remove(null)) {
            continue;
        }
    }

    /** What lies over the tile that the game explains on hover: corruption, acid, fire, fog. */
    private List<GridMapBase.RegionEntry> ground(int x, int y) {
        List<GridMapBase.RegionEntry> out = new ArrayList<GridMapBase.RegionEntry>();
        GridMapBase.GridEntry entry = map.tiles.get(x, y);
        if (entry != null) {
            for (GridMapBase.RegionEntry region : entry.regions) {
                if (groundName(region.region) != null) {
                    out.add(region);
                }
            }
        }
        return out;
    }

    String groundName(Region region) {
        return Actors.clean(d.gameStrings.dynamicOptional("regionTooltip." + region.id + ".name"));
    }

    // Ground that helps the heroes, or hurts only their foes.
    static final java.util.Set<String> KIND_GROUND = new java.util.HashSet<String>(java.util.Arrays.asList(
            "celestialRegion", "celestialRegionUpgrade", "ecthis_thrixlDamageRegion"));

    // Marked, explored or not, for what will or may come down on whoever stands there.
    private static final java.util.Set<String> WARNINGS = new java.util.HashSet<String>(java.util.Arrays.asList(
            "DRAUVEN_FIREBALL_PREPARED", "TRAPPED_TILE_ENEMY", "AMBUSH_TILE_ENEMY", "POISON"));

    // Marks of a kind that touch are one place to go to.
    private void addWarnings(List<Spot> out) {
        java.util.Map<String, List<Spot>> marked = new java.util.HashMap<String, List<Spot>>();
        for (int y = bounds.minY; y <= bounds.maxY; y++) {
            for (int x = bounds.minX; x <= bounds.maxX; x++) {
                GridMapBase.GridEntry entry = map.tiles.get(x, y);
                if (entry == null) {
                    continue;
                }
                for (GridMapBase.RegionEntry region : entry.regions) {
                    if (region.feedbackType == null || !WARNINGS.contains(region.feedbackType)) {
                        continue;
                    }
                    List<Spot> kind = marked.get(region.feedbackType);
                    if (kind == null) {
                        kind = new ArrayList<Spot>();
                        marked.put(region.feedbackType, kind);
                    }
                    Spot spot = new Spot(x, y);
                    boolean touches = false;
                    for (Spot other : kind) {
                        touches |= Math.abs(other.x - x) <= 1 && Math.abs(other.y - y) <= 1;
                    }
                    kind.add(spot);
                    if (!touches && !out.contains(spot)) {
                        out.add(spot);
                    }
                }
            }
        }
    }

    private void addHarmfulGround(List<Spot> out) {
        for (int y = bounds.minY; y <= bounds.maxY; y++) {
            for (int x = bounds.minX; x <= bounds.maxX; x++) {
                Spot spot = new Spot(x, y);
                if (!known(x, y) || out.contains(spot)) {
                    continue;
                }
                for (GridMapBase.RegionEntry ground : ground(x, y)) {
                    if (!KIND_GROUND.contains(ground.region.id)) {
                        out.add(spot);
                        break;
                    }
                }
            }
        }
    }

    // Scenery the game would name on hover; walls and trim have no name but their asset's.
    boolean named(Entity scenery) {
        Status status = Status.any(scenery);
        String name = Units.name(d, scenery);
        return status != null && !status.hasAspect("nonInteractive") && name != null
                && !name.equals(StaticScenery.of(scenery).sceneryId);
    }

    /** While a target is being chosen, whether the tile is one; else what moving there costs. */
    public String aim(int x, int y) {
        if (aimedAt(x, y)) {
            return Loc.get("ui", choosingSource() ? "board.source" : "board.target");
        }
        int cost = moveCost(x, y);
        return cost == 0 ? null : Loc.get("ui", cost == 1 ? "board.move_one" : "board.move_all", "n", cost);
    }

    /** Whether the ability in hand, a move aside, can take the tile. */
    boolean aimedAt(int x, int y) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getSelectedAction();
        return action != null && action.effect.verb != Effect.Verb.MOVE && isTarget(selection.getChoosingTarget(), x, y);
    }

    /** The actions a move there costs the one about to make it; 0 where there is none to make. */
    int moveCost(int x, int y) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getSelectedAction();
        if (action == null || action.effect.verb != Effect.Verb.MOVE) {
            return 0;
        }
        Entity mover = d.entities.entity(selection.selectedEntity());
        com.worldwalkergames.legacy.client.mission.PathfindingState paths = mover == null ? null
                : mover.anyComponent(com.worldwalkergames.legacy.client.mission.PathfindingState.class);
        MapLocation from = mover == null ? null : MapLocation.any(mover);
        if (paths == null || from == null || from.has(x, y) || !paths.hasPath(x, y)
                || !map.locationIsLegalToEndTurn(from, x, y, false)) {
            return 0;
        }
        int cost = (int) Math.ceil(paths.getCost(x, y));
        int left = (int) Status.of(mover).getStat(Stats.ACTIONS);
        return cost <= 0 || cost > left ? 0 : cost;
    }

    // The game draws lightning from the mystic to it.
    static boolean interfused(Status status) {
        return status != null && status.hasAnyAspect("interfusedWithMystic|");
    }

    /** Whether what is being chosen is the interfused thing to strike from, the target coming after. */
    public boolean choosingSource() {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction.Target choosing = selection == null ? null : selection.getChoosingTarget();
        return choosing != null && isSource(choosing);
    }

    private static boolean isSource(PotentialAction.Target target) {
        return target.abilityTarget.role == Role.source
                && "interfusedWithEntity".equals(target.abilityTarget.relationship);
    }

    /**
     * What an ability strikes from when that is not the one using it, "from
     * Forge, 10 5": its range and line of sight are that thing's. Where several
     * would do the player picks one first. Null for any other ability.
     */
    public static String source(LegacyViewDependencies d, PotentialAction action) {
        PotentialAction.Target source = action.getTargetByRole(Role.source);
        Board board = source == null || !isSource(source) ? null : of(d);
        if (board == null) {
            return null;
        }
        UISelectionState selection = UISelectionState.any(d.entities);
        boolean open = selection != null && selection.getChoosingTarget() == source; // the one under the cursor is no choice yet
        if (source.choices.size == 0 || open) {
            return source.matches.size > 1 ? Loc.get("ui", "ability.choose_source") : null;
        }
        Entity from = d.entities.entity(source.firstChoice().entityId);
        MapLocation at = from == null ? null : MapLocation.any(from);
        if (at == null) {
            return null;
        }
        Spot spot = board.spot(at);
        return Loc.get("ui", "ability.source", "what", Units.name(d, from), "where", board.coords(spot.x, spot.y));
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
            Spot spot = at == null ? new Spot(match.tileX, match.tileY) : spot(at);
            out.add(new int[] {spot.x, spot.y});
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

    /** A tile, as a point to go to. */
    public static final class Spot {
        public final int x;
        public final int y;

        public Spot(int x, int y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Spot && ((Spot) o).x == x && ((Spot) o).y == y;
        }

        @Override
        public int hashCode() {
            return 31 * x + y;
        }
    }

    /** What the map holds worth going to, in the order the keys turn through it. */
    public enum Interest {
        targets, enemies, heroes, interfused, goals, escape, rewards, hazards, doors, scenery
    }

    /** Where they are; the units are the caller's, as the portraits show them. */
    public List<Spot> points(Interest what) {
        List<Spot> out = new ArrayList<Spot>();
        switch (what) {
            case targets:
                for (int[] at : targets(0, 0)) {
                    out.add(new Spot(at[0], at[1]));
                }
                break;
            case interfused:
                for (Status status : d.entities.components(Status.class)) {
                    MapLocation at = interfused(status) ? MapLocation.any(status) : null;
                    if (at != null) {
                        out.add(spot(at));
                    }
                }
                break;
            case goals:
                List<Mark> floor = new ArrayList<Mark>();
                for (Mark mark : marks()) {
                    if (mark.spawn) {
                        continue;
                    }
                    boolean said = false; // tiles that touch are one place to go to
                    for (Mark other : floor) {
                        said |= mark.at == null && mark.goal.equals(other.goal)
                                && Math.abs(mark.tile.x - other.tile.x) <= 1 && Math.abs(mark.tile.y - other.tile.y) <= 1;
                    }
                    if (mark.at == null) {
                        floor.add(mark);
                    }
                    if (!said) {
                        out.add(mark.at == null ? mark.tile : spot(mark.at));
                    }
                }
                break;
            case escape:
                for (List<Spot> exit : exits()) {
                    out.add(exit.get(0));
                }
                break;
            case rewards:
                // They run out, and the map shows them from the start, explored or not.
                for (Status status : d.entities.components(Status.class)) {
                    MapLocation at = alwaysShown(status) ? MapLocation.any(status) : null;
                    if (at != null) {
                        out.add(spot(at));
                    }
                }
                break;
            case hazards:
                add(out, Hazard.class);
                addHarmfulGround(out);
                addWarnings(out);
                break;
            case doors:
                add(out, Door.class);
                break;
            case scenery:
                add(out, StaticScenery.class);
                break;
            default:
        }
        return out;
    }

    /** What a point of the map is called there, for those alike to be gone through together: "Barrel". */
    public List<String> kinds(Interest what, Spot at) {
        List<String> out = new ArrayList<String>();
        switch (what) {
            case heroes: // no two alike
            case escape:
                return out;
            case doors:
                Entity door = door(at.x, at.y);
                if (door != null) {
                    out.add(Loc.get("ui", Door.of(door).open ? "board.door_open" : "board.door_closed"));
                }
                break;
            case scenery:
                out.add(Units.name(d, standing(at.x, at.y, StaticScenery.class)));
                break;
            case hazards:
                out.add(Units.name(d, standing(at.x, at.y, Hazard.class)));
                GridMapBase.GridEntry entry = map.tiles.get(at.x, at.y);
                if (entry == null) {
                    break;
                }
                for (GridMapBase.RegionEntry region : entry.regions) {
                    String ground = KIND_GROUND.contains(region.region.id) || !known(at.x, at.y) ? null
                            : groundName(region.region);
                    if (ground != null) {
                        out.add(ground);
                    } else if (region.feedbackType != null && WARNINGS.contains(region.feedbackType)) {
                        out.add(Loc.getOrDefault("ui", "mark." + region.feedbackType, null));
                    }
                }
                break;
            case goals:
                for (Mark mark : marks()) {
                    if (!mark.spawn && at.equals(mark.at == null ? mark.tile : spot(mark.at))) {
                        out.add(mark.goal);
                    }
                }
                break;
            default:
                Entity subject = subject(at.x, at.y);
                out.add(Units.name(d, subject != null ? subject : standing(at.x, at.y, Hazard.class)));
        }
        while (out.remove(null)) {
            continue;
        }
        return out;
    }

    private void add(List<Spot> out, Class<? extends com.worldwalkergames.engine.Component> kind) {
        for (com.worldwalkergames.engine.Component c : d.entities.components(kind)) {
            MapLocation at = MapLocation.any(c);
            Spot spot = at == null ? null : spot(at);
            if (spot != null && known(spot.x, spot.y)
                    && (kind != StaticScenery.class || named(at.entity()) && door(spot.x, spot.y) == null)) {
                out.add(spot);
            }
        }
    }

    /**
     * The tile to know it by: of those it stands on, the first in sight, else
     * the first explored, else its corner. A big foe may show only a flank.
     */
    public Spot spot(MapLocation at) {
        Spot explored = null;
        for (int i = 0; at.footprint != null && i < at.footprint.elements.size; i++) {
            Region.Element element = at.footprint.elements.get(i);
            Spot tile = new Spot(at.x + element.dx, at.y + element.dy);
            if (seen(tile.x, tile.y)) {
                return tile;
            }
            if (explored == null && known(tile.x, tile.y)) {
                explored = tile;
            }
        }
        return explored != null ? explored : corner(at);
    }

    // Its corner, unless its shape leaves that out.
    private static Spot corner(MapLocation at) {
        for (int dy = 0; dy < at.footprintHeight; dy++) {
            for (int dx = 0; dx < at.footprintWidth; dx++) {
                if (at.has(at.x + dx, at.y + dy)) {
                    return new Spot(at.x + dx, at.y + dy);
                }
            }
        }
        return new Spot(at.x, at.y);
    }

    private static final String ESCAPE_ZONE = "ESCAPE_ZONE";

    // The game colours these tiles, explored or not.
    boolean escape(int x, int y) {
        GridMapBase.GridEntry entry = map.tiles.get(x, y);
        if (entry != null) {
            for (GridMapBase.RegionEntry region : entry.regions) {
                if (ESCAPE_ZONE.equals(region.feedbackType)) {
                    return true;
                }
            }
        }
        return false;
    }

    // Said elsewhere: the way out, a door, and what a mystic is interfused with.
    private static final java.util.Set<String> SAID = new java.util.HashSet<String>(java.util.Arrays.asList(
            ESCAPE_ZONE, "INTERFUSED_ENTITY"));
    // Laid by someone, all around them.
    static final java.util.Set<String> AROUND = new java.util.HashSet<String>(java.util.Arrays.asList(
            "AMBUSH_TILE", "AMBUSH_TILE_ENEMY", "ATTACK_RANGE", "THREATEN", "THREATEN_SECONDARY",
            "FRIENDLY_EFFECT_RANGE", "INSPIRATION", "SPIRITBLADE"));
    // Where a hero can stand to use something: a catapult, a switch, a healing stone.
    static final java.util.Set<String> REACH = new java.util.HashSet<String>(java.util.Arrays.asList(
            "FRIENDLY_EFFECT_SUGGESTION", "FRIENDLY_EFFECT_SUGGESTION_SHINE"));
    private static final java.util.Set<String> UNKNOWN = new java.util.HashSet<String>();

    /**
     * What else the game draws on a tile, explored or not: ambushes, guarded
     * ground, traps, attacks about to land, auras. It gives these no words.
     */
    private void zones(List<String> parts, int x, int y) {
        GridMapBase.GridEntry entry = map.tiles.get(x, y);
        if (entry == null) {
            return;
        }
        for (GridMapBase.RegionEntry region : entry.regions) {
            String type = region.feedbackType;
            if (type == null || SAID.contains(type) || "doorRegion".equals(region.region.id)) {
                continue;
            }
            String said = groundName(region.region); // on explored ground this is said already
            said = said != null ? said : zone(region, type, x, y);
            if (said != null && !parts.contains(said)) {
                parts.add(said);
            }
        }
    }

    private String zone(GridMapBase.RegionEntry region, String type, int x, int y) {
        String id = region.region.id;
        String what = Loc.getOrDefault("ui", "mark." + id, null);
        boolean named = what != null;
        what = named ? what : Loc.getOrDefault("ui", "mark." + type, null);
        boolean reach = !named && REACH.contains(type);
        if (what == null && !reach) {
            if (UNKNOWN.add(type + " " + id)) {
                wm.contracts.WmLog.info("tile marked by the game, no words for it: " + type + ", region " + id);
            }
            return null;
        }
        if (!reach && !AROUND.contains(type) && !"dismalAuraFeedbackRegion".equals(id)) {
            return what;
        }
        MapLocation from = region.mapLocation;
        if (from.has(x, y)) {
            return null; // on the one it is around, whose own line and tooltip tell of it
        }
        Entity by = from.entity();
        Spot at = spot(from);
        String who = !seen(at.x, at.y) ? null : by.contains(Individual.class)
                ? Actors.clean(d.gameStrings.shortName(d.entities, by)) : Units.name(d, by);
        if (reach) {
            return who == null ? Loc.get("ui", "board.reach") : Loc.get("ui", "board.reach_of", "who", who);
        }
        // With the foe named, "enemy" need not be said.
        return who == null ? what : Loc.get("ui", "board.mark_from", "who", who, "what",
                Loc.getOrDefault("ui", "mark_by." + (named ? id : type), what));
    }

    /** The ways out open to the player's side: each a patch of tiles that touch, the lowest first. */
    public List<List<Spot>> exits() {
        LocalPlayer player = LocalPlayer.any(d.entities);
        List<Spot> left = new ArrayList<Spot>();
        for (MapLocation at : d.entities.components(MapLocation.class)) {
            if (player == null || player.participant == null
                    || !player.participant.factionId.equals(Controlled.getFactionId(at.entity()))) {
                continue;
            }
            for (Region region : at.regions.values()) {
                for (int i = 0; ESCAPE_ZONE.equals(region.feedbackType) && i < region.elements.size; i++) {
                    Spot spot = new Spot(at.x + region.elements.get(i).dx, at.y + region.elements.get(i).dy);
                    if (escape(spot.x, spot.y) && !left.contains(spot)) { // the map leaves out what is no floor
                        left.add(spot);
                    }
                }
            }
        }
        java.util.Collections.sort(left, new java.util.Comparator<Spot>() {
            @Override
            public int compare(Spot a, Spot b) {
                return a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(b.x, a.x);
            }
        });
        List<List<Spot>> out = new ArrayList<List<Spot>>();
        while (!left.isEmpty()) {
            List<Spot> exit = new ArrayList<Spot>();
            exit.add(left.remove(0));
            for (int i = 0; i < exit.size(); i++) {
                for (Spot spot : new ArrayList<Spot>(left)) {
                    if (Math.abs(spot.x - exit.get(i).x) <= 1 && Math.abs(spot.y - exit.get(i).y) <= 1) {
                        left.remove(spot);
                        exit.add(spot);
                    }
                }
            }
            out.add(exit);
        }
        return out;
    }

    /** The one of these closest to a tile. */
    public static Spot nearest(List<Spot> spots, Spot to) {
        Spot best = null;
        for (Spot spot : spots) {
            if (best == null || distance(new int[] {spot.x, spot.y}, to.x, to.y)
                    < distance(new int[] {best.x, best.y}, to.x, to.y)) {
                best = spot;
            }
        }
        return best;
    }

    /** What the game marks on the map for one of its goals. */
    static final class Mark {
        final MapLocation at; // null where it marks bare floor
        final Spot tile;
        final String goal;
        final boolean spawn; // a warning, not a place to go: foes come in here

        Mark(MapLocation at, Spot tile, String goal, String type) {
            this.spawn = "ENEMY_SPAWN".equals(type);
            this.at = at;
            this.tile = tile;
            this.goal = goal;
        }
    }

    List<Mark> marks() {
        List<Mark> out = new ArrayList<Mark>();
        for (Objective goal : Objective.all(d.entities)) {
            if (goal.type != GameType.MISSION || !(goal.visible || goal.feedbackVisibleAnyway)) {
                continue;
            }
            for (int i = 0; i < goal.feedback.size; i++) {
                Objective.Feedback mark = goal.feedback.get(i);
                Array<Action.ActionTarget> targets = mark.mission == null ? null : goal.targets.getAll(mark.role);
                for (int t = 0; targets != null && t < targets.size; t++) {
                    Action.ActionTarget target = targets.get(t);
                    if (target.entityId == null) {
                        if (map.getTile(target.tileX, target.tileY) != null
                                && (!mark.onlyShowIfVisibleTerrain || known(target.tileX, target.tileY))) {
                            out.add(new Mark(null, new Spot(target.tileX, target.tileY),
                                    Actors.clean(d.gameStrings.objectiveName(d.entities, goal)), mark.mission));
                        }
                        continue;
                    }
                    MapLocation at = MapLocation.byId(d.entities, target.entityId);
                    Status status = at == null ? null : Status.any(at);
                    boolean gone = status != null && at.hasSibling(Individual.class) && !status.isAlive();
                    if (at != null && !gone && (!mark.onlyShowIfVisibleTerrain || known(at.x, at.y))) {
                        out.add(new Mark(at, null, Actors.clean(d.gameStrings.objectiveName(d.entities, goal)),
                                mark.mission));
                    }
                }
            }
        }
        return out;
    }

    // What is at stake on a tile: a way out, the goal it serves, and how long a reward there lasts.
    private void stakes(List<String> parts, int x, int y) {
        if (escape(x, y)) {
            parts.add(Loc.get("ui", "board.escape"));
        }
        zones(parts, x, y);
        for (Mark mark : marks()) {
            if (mark.at == null ? mark.tile.x == x && mark.tile.y == y : mark.at.has(x, y)) {
                String name = mark.at == null ? null : Units.name(d, mark.at.entity());
                if (!known(x, y) && name != null && !parts.contains(name)) {
                    parts.add(0, name);
                }
                String goal = mark.spawn ? Loc.get("ui", "mark.ENEMY_SPAWN")
                        : Loc.get("ui", "event.goal", "goal", mark.goal);
                if (!parts.contains(goal)) {
                    parts.add(goal);
                }
            }
        }
        Entity reward = known(x, y) ? standing(x, y, Status.class) : shownUnexplored(x, y);
        Status status = reward == null ? null : Status.any(reward);
        if (status != null && status.hasAspect(REWARD_TIMER)) {
            int left = (int) status.getAspectInstance(REWARD_TIMER).value;
            parts.add(Loc.get("ui", left == 1 ? "board.turn_left" : "board.turns_left", "n", left));
        }
    }

    /** A tile told from another: what is there, then the way, "Rager, 5/8 Health, 2 east, 3 north". */
    public String fromAfar(Spot here, Spot there) {
        List<String> parts = new ArrayList<String>();
        parts.add(contents(there.x, there.y));
        way(parts, here, there);
        if (here.equals(there)) {
            parts.add(Loc.get("ui", "overland.here"));
        }
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }

    /** "2 east, 3 north"; empty for the same tile. */
    public static String way(Spot here, Spot there) {
        List<String> parts = new ArrayList<String>();
        way(parts, here, there);
        return Actors.join(parts);
    }

    /** The same, between two of the map's own tiles. */
    static String way(int fromX, int fromY, int toX, int toY) {
        List<String> parts = new ArrayList<String>();
        way(parts, fromX, fromY, toX, toY);
        return Actors.join(parts);
    }

    private static void way(List<String> parts, Spot here, Spot there) {
        way(parts, here.x, here.y, there.x, there.y);
    }

    private static void way(List<String> parts, int fromX, int fromY, int toX, int toY) {
        way(parts, toX - fromX, "compass.w", "compass.e"); // the map's x runs leftwards
        way(parts, toY - fromY, "compass.n", "compass.s");
    }

    private static void way(List<String> parts, int by, String more, String less) {
        if (by != 0) {
            parts.add(Loc.get("ui", "board.way", "n", Math.abs(by), "way", Loc.get("ui", by > 0 ? more : less)));
        }
    }

    /** What a tile reads, but for where it is: tiles with the same are skipped over together. */
    public String reading(int x, int y) {
        return contents(x, y) + "|" + aim(x, y);
    }

    private static int distance(int[] at, int x, int y) {
        return (at[0] - x) * (at[0] - x) + (at[1] - y) * (at[1] - y);
    }

    /**
     * What the action being aimed would do, once the game has worked it out:
     * "72%, 2-3 damage, Rubble: 1 damage", the thing aimed at first and unnamed,
     * then whatever else it touches. Null before, and where
     * nothing is aimed.
     */
    public static String prediction(LegacyViewDependencies d, Entity aimedAt) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getHighestPriorityAction();
        ActionOutcomeSummary p = outcome(d);
        if (p == null || !p.adequate || p.numberOfRuns <= 0 || action.effect.verb == Effect.Verb.MOVE) {
            return null;
        }
        List<String> parts = new ArrayList<String>();
        // An attack of several parts counts a success for each.
        float chance = Math.min(1f, p.successfulRuns / p.numberOfRuns);
        if (action.effect.verb == Effect.Verb.ATTACK || chance < 1f) {
            parts.add((int) Math.floor(chance * 100) + "%");
        }
        int first = parts.size();
        for (ActionOutcomeSummary.EntityPrediction ep : p.entitySummaries.values()) {
            Entity e = d.entities.entity(ep.entityId);
            List<String> does = new ArrayList<String>();
            amount(does, d, "prediction.damage", ep.runsWithAnyDamage, ep.minDamage, ep.maxDamage);
            amount(does, d, "prediction.shred", ep.runsWithAnyShred, ep.minShred, ep.maxShred);
            amount(does, d, "prediction.wardingShred", ep.runsWithAnyWardingShred, ep.minWardingShred,
                    ep.maxWardingShred);
            if (e == null || does.isEmpty()) {
                continue;
            }
            if (e == aimedAt) {
                parts.add(first, Actors.join(does));
            } else {
                parts.add(Loc.get("ui", "comic.says", "who", Units.name(d, e), "text", Actors.join(does)));
            }
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    /** The game's forecast as it stands: a new one for each target, a frame after the cursor has moved. */
    public static ActionOutcomeSummary outcome(LegacyViewDependencies d) {
        UISelectionState selection = UISelectionState.any(d.entities);
        PotentialAction action = selection == null ? null : selection.getHighestPriorityAction();
        return action == null ? null : action.prediction;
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

    /** The map's own tooltip for what stands there, abilities and all, a line each, then for the ground itself; S says what is beside it. */
    public List<String> details(int x, int y) {
        List<String> out = new ArrayList<String>();
        Entity unit = known(x, y) ? unit(x, y) : null;
        String extent = unit == null ? null : extent(unit);
        if (extent != null) {
            out.add(extent);
        }
        Entity e = subject(x, y);
        if (e != null) {
            out.addAll(Units.tooltip(d, e,
                    com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode.mission));
        } else if (known(x, y)) {
            String cover = terrainCover(map.getTile(x, y));
            if (cover != null) {
                out.add(cover);
            }
        }
        if (known(x, y)) {
            for (GridMapBase.RegionEntry ground : ground(x, y)) {
                String does = Actors.clean(d.gameStrings.processTags(
                        d.gameStrings.dynamic("regionTooltip." + ground.region.id + ".blurb"), d.entities,
                        RoleMap.with(Role.self, ground.mapLocation.id())));
                String line = does == null ? groundName(ground.region)
                        : Loc.get("ui", "comic.says", "who", groundName(ground.region), "text", does);
                boolean said = false; // a foe that leaves corruption has it explained in its own tooltip
                for (String other : out) {
                    said |= other.startsWith(line);
                }
                if (!said) {
                    out.add(line);
                }
            }
        }
        return out;
    }

    // Walls and fences have no tooltip to say the cover they give, so it is said as scenery's does,
    // by the strengths of the game's CoverCalculator. Null for what gives none.
    private String terrainCover(TerrainTile tile) {
        switch (tile.type) {
            case WALL:
            case SCENERY_WALL:
            case PIT_WALL:
            case BLOCKED_FLOOR:
            case SCENERY_FENCE:
                return Actors.clean(d.gameStrings.ui("characterTip.goodCover"));
            case FENCE:
                return Actors.clean(d.gameStrings.ui("characterTip.midCover"));
            default:
                return null;
        }
    }

    /** What stands beside it, "north: wall. east: Bookshelf": cover, walls, whoever is adjacent. Null for nothing. */
    public String around(int x, int y) {
        List<String> out = new ArrayList<String>();
        String[] sides = {"compass.n", "compass.e", "compass.s", "compass.w"};
        int[][] steps = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            int nx = x + steps[i][0];
            int ny = y + steps[i][1];
            List<String> beside = new ArrayList<String>();
            Entity unit = unit(x, y);
            boolean same = unit != null && MapLocation.of(unit).has(nx, ny); // a big one is not its own neighbour
            if (contains(nx, ny) && known(nx, ny) && !same) {
                contents(beside, nx, ny);
            }
            if (!beside.isEmpty()) {
                out.add(Loc.get("ui", "comic.says", "who", Loc.get("ui", sides[i]), "text", Actors.join(beside)));
            }
        }
        StringBuilder said = new StringBuilder();
        for (String side : out) {
            said.append(said.length() > 0 ? ". " : "").append(side);
        }
        return said.length() == 0 ? null : said.toString();
    }
}
