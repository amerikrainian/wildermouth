package wm.module.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.mission.model.Door;
import com.worldwalkergames.legacy.game.mission.model.Hazard;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.mission.model.TerrainTile;
import com.worldwalkergames.legacy.game.model.GridMapBase;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.contracts.Dispatcher;
import wm.core.loc.Loc;
import wm.core.settings.Announcements;
import wm.core.settings.ChoiceSetting;
import wm.core.sound.Cue;
import wm.module.screens.Actors;
import wm.module.settings.ModSettings;
import wm.module.settings.Parts;

/**
 * A tile as the facts the player's settings arrange, each under its name of
 * {@link Parts}: what kind of thing is there says which readout and which
 * page of the control buffer are its own.
 */
public final class Tiles {
    private Tiles() {
    }

    // What a neighbour's line has: what is there, not what is at stake on it.
    private static final List<String> STANDING = Arrays.asList(Parts.LABEL, Parts.SIZE, Parts.HEALTH, Parts.ARMOR,
            Parts.WARDING, Parts.CONDITIONS, Parts.ACTIONS, Parts.PLAYER, Parts.BENEATH, Parts.COVER, Parts.HAZARD,
            Parts.INTERFUSED, Parts.GROUND);

    /** "enemy", "scenery", "wall": the last word of its readout's and its buffer page's names. */
    public static String kind(Board board, int x, int y) {
        switch (TileCues.base(board, x, y)) {
            case ENEMY:
                return "enemy";
            case HERO:
                return "hero";
            case ALLY:
                return "ally";
            case FLOOR:
                Entity scenery = board.standing(x, y, StaticScenery.class);
                return scenery != null && board.named(scenery) ? "scenery" : "floor"; // it can be walked over
            case WALL:
                return "wall";
            case BARRIER:
                return "barrier";
            case PIT:
                return "pit";
            case DOOR_OPEN:
            case DOOR_CLOSED:
                return "door";
            case UNEXPLORED:
                return "unexplored";
            default:
                return "scenery";
        }
    }

    public static String readout(String kind) {
        return Announcements.TILES + "." + kind;
    }

    private static Announcements settings() {
        return ModSettings.get().announcements;
    }

    // ---- the facts ----

    // Every part of a tile asks for them, several times a frame.
    private static long frame = -1;
    private static final Map<String, Map<String, String>> KEPT = new HashMap<String, Map<String, String>>();

    /** All that is so of a tile but its forecast, worded as readout id has it. */
    public static Map<String, String> facts(LegacyViewDependencies d, int x, int y, String id) {
        if (frame != Dispatcher.frameCount()) {
            frame = Dispatcher.frameCount();
            KEPT.clear();
        }
        String key = System.identityHashCode(d.entities) + " " + x + " " + y + " " + id;
        Map<String, String> facts = KEPT.get(key);
        if (facts == null) {
            facts = facts(Board.of(d), x, y, id);
            KEPT.put(key, facts);
        }
        return facts;
    }

    private static Map<String, String> facts(Board board, int x, int y, String id) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        List<String> said = new ArrayList<String>(); // each thing once, under the first name it has
        if (board.known(x, y)) {
            standing(board, x, y, id, out, said);
        } else {
            Entity shown = board.shownUnexplored(x, y);
            List<String> names = new ArrayList<String>();
            String name = shown == null ? null : Units.name(board.d, shown);
            if (name != null) {
                names.add(name);
            }
            for (Board.Mark mark : board.marks(x, y)) {
                String marked = mark.at == null ? null : Units.name(board.d, mark.at.entity());
                if (marked != null && !names.contains(marked)) {
                    names.add(0, marked);
                }
            }
            boolean none = board.map.getTile(x, y) == null;
            if (none) {
                names.add(Loc.get("ui", "board.nothing"));
            } else {
                out.put(Parts.SIGHT, Loc.get("ui", "board.unseen"));
            }
            put(out, Parts.LABEL, names);
        }
        if (board.escape(x, y)) {
            out.put(Parts.ESCAPE, Loc.get("ui", "board.escape"));
        }
        List<String> zones = new ArrayList<String>(said);
        board.zones(zones, x, y);
        put(out, Parts.ZONES, zones.subList(said.size(), zones.size()));
        List<String> goals = new ArrayList<String>();
        for (Board.Mark mark : board.marks(x, y)) {
            String goal = mark.spawn ? Loc.get("ui", "mark.ENEMY_SPAWN") : Loc.get("ui", "event.goal", "goal", mark.goal);
            if (!zones.contains(goal) && !goals.contains(goal)) {
                goals.add(goal);
            }
        }
        put(out, Parts.GOALS, goals);
        out.put(Parts.TURNS_LEFT, board.turnsLeft(x, y));
        if (board.known(x, y) && !board.seen(x, y)) {
            out.put(Parts.SIGHT, Loc.get("ui", "board.out_of_sight"));
        }
        out.put(Parts.AIM, board.aim(x, y));
        out.put(Parts.COORDS, board.coords(x, y));
        return out;
    }

    private static void standing(Board board, int x, int y, String id, Map<String, String> out, List<String> said) {
        LegacyViewDependencies d = board.d;
        Entity unit = board.unit(x, y);
        if (unit != null) {
            Units.facts(d, unit, id, out);
            out.put(Parts.SIZE, board.size(unit));
            said.add(Units.name(d, unit));
        }
        Entity door = board.door(x, y);
        Entity scenery = board.standing(x, y, StaticScenery.class);
        String thing = door != null ? Loc.get("ui", Door.of(door).open ? "board.door_open" : "board.door_closed")
                : scenery != null && board.named(scenery) ? Units.name(d, scenery) : null;
        if (thing != null) {
            out.put(unit != null ? Parts.BENEATH : Parts.LABEL, thing);
            said.add(thing);
            if (unit == null && door == null) {
                Units.vitals(d, Status.of(scenery), id, out);
            }
        }
        Entity hazard = board.standing(x, y, Hazard.class);
        String burning = hazard == null ? null : Units.name(d, hazard);
        out.put(Parts.HAZARD, burning);
        said.add(burning);
        if (scenery != null && Board.interfused(Status.any(scenery)) || hazard != null && Board.interfused(Status.any(hazard))) {
            out.put(Parts.INTERFUSED, Loc.get("ui", "board.interfused"));
        }
        TerrainTile tile = board.map.getTile(x, y);
        if (unit == null && thing == null && hazard == null && !tile.walkable()) {
            out.put(Parts.LABEL, Loc.get("ui", solid(tile)));
        }
        if (unit == null && !tile.walkable()) {
            out.put(Parts.COVER, cover(board, x, y));
        }
        List<String> ground = new ArrayList<String>();
        for (GridMapBase.RegionEntry region : board.ground(x, y)) {
            String name = board.groundName(region.region);
            if (!said.contains(name) && !ground.contains(name)) { // a fire is a hazard and burns the ground under it
                ground.add(name);
            }
        }
        put(out, Parts.GROUND, ground);
        said.addAll(ground);
    }

    private static String solid(TerrainTile tile) {
        switch (tile.type) {
            case WALL:
            case SCENERY_WALL:
            case PIT_WALL:
                return "board.wall";
            case FENCE:
            case SCENERY_FENCE:
                return "board.fence";
            case PIT:
                return "board.pit";
            default:
                return "board.blocked";
        }
    }

    // As the game's CoverCalculator has it; null for a pit or a door, which are not there to hide behind.
    private static String cover(Board board, int x, int y) {
        Cue cue = TileCues.base(board, x, y);
        switch (cue) {
            case SCENERY_GOOD:
                return Loc.get("ui", "cover.good");
            case SCENERY_SOME:
                return Loc.get("ui", "cover.some");
            case SCENERY_NONE:
                return Loc.get("ui", "cover.none");
            case WALL:
            case BARRIER:
                int strength = Board.coverOf(board.map.getTile(x, y));
                return strength == 0 ? null : Loc.get("ui", strength > 1 ? "cover.good" : "cover.some");
            default:
                return null;
        }
    }

    private static void put(Map<String, String> out, String part, List<String> texts) {
        if (!texts.isEmpty()) {
            out.put(part, Actors.join(new ArrayList<String>(texts)));
        }
    }

    // ---- lines of them ----

    private static String line(LegacyViewDependencies d, int x, int y, List<String> only, List<String> but) {
        String id = readout(kind(Board.of(d), x, y));
        Map<String, String> facts = new HashMap<String, String>(facts(d, x, y, id));
        if (only != null) {
            facts.keySet().retainAll(only);
        }
        facts.keySet().removeAll(but);
        return settings().compose(id, facts);
    }

    /** What a tile says, but for where it is: tiles with the same are skipped over together. */
    public static String reading(LegacyViewDependencies d, int x, int y) {
        return kind(Board.of(d), x, y) + "|" + line(d, x, y, null, Arrays.asList(Parts.COORDS));
    }

    /** What must be said of a tile whose every part is silenced and which makes no sound either: null where one is heard. */
    public static String unheard(LegacyViewDependencies d, int x, int y, String forecast) {
        Board board = Board.of(d);
        String id = readout(kind(board, x, y));
        Map<String, String> facts = new HashMap<String, String>(facts(d, x, y, id));
        facts.put(Parts.FORECAST, forecast);
        if (settings().compose(id, facts) != null || wm.module.sound.BoardSounds.heard(TileCues.base(board, x, y))) {
            return null;
        }
        String name = facts.get(Parts.LABEL);
        return name != null ? name : facts.get(Parts.SIGHT) != null ? facts.get(Parts.SIGHT) : facts.get(Parts.COORDS);
    }

    /** A tile told from another: what is there, then the way, "Rager, 5/8 Health, 2 east, 3 north". */
    public static String fromAfar(LegacyViewDependencies d, Board.Spot here, Board.Spot there) {
        Map<String, String> parts = new HashMap<String, String>();
        parts.put(Parts.WHAT, line(d, there.x, there.y, null, Arrays.asList(Parts.COORDS, Parts.AIM)));
        parts.put(Parts.WAY, here.equals(there) ? Loc.get("ui", "overland.here") : Board.way(here, there));
        parts.put(Parts.COORDS, Board.of(d).coords(there.x, there.y));
        String said = settings().compose(Parts.AFAR, parts);
        return said != null ? said : Board.way(here, there);
    }

    /** What stands beside it, "north: wall. east: Bookshelf": cover, walls, whoever is adjacent. Null for nothing. */
    public static String around(LegacyViewDependencies d, int x, int y) {
        Board board = Board.of(d);
        int[][] steps = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        boolean names = Parts.NAMES.equals(((ChoiceSetting) settings().page(Parts.AROUND).child("detail")).get());
        Map<String, List<String>> sides = new HashMap<String, List<String>>();
        for (int i = 0; i < 4; i++) {
            int nx = x + steps[i][0];
            int ny = y + steps[i][1];
            Entity unit = board.unit(x, y);
            boolean same = unit != null && com.worldwalkergames.legacy.game.mission.model.MapLocation.of(unit).has(nx, ny); // a big one is not its own neighbour
            if (!board.contains(nx, ny) || !board.known(nx, ny) || same) {
                continue;
            }
            String beside = names ? facts(d, nx, ny, readout(kind(board, nx, ny))).get(Parts.LABEL)
                    : line(d, nx, ny, STANDING, new ArrayList<String>());
            if (beside != null) {
                sides.put(Parts.SIDES[i], Arrays.asList(Loc.get("ui", "comic.says", "who",
                        Loc.get("ui", "part." + Parts.SIDES[i]).toLowerCase(java.util.Locale.ROOT), "text", beside)));
            }
        }
        List<String> said = settings().lines(Parts.AROUND, sides);
        return said.isEmpty() ? null : String.join(". ", said);
    }

    // ---- the control buffer ----

    /** The lines the game and the mod explain a tile with, by {@link Parts}. */
    public static Map<String, List<String>> sections(LegacyViewDependencies d, int x, int y) {
        Board board = Board.of(d);
        Map<String, List<String>> out = new HashMap<String, List<String>>();
        Entity unit = board.known(x, y) ? board.unit(x, y) : null;
        String extent = unit == null ? null : board.extent(unit);
        if (extent != null) {
            out.put(Parts.EXTENT, Arrays.asList(extent));
        }
        Entity e = board.subject(x, y);
        if (e != null) {
            out.putAll(Units.sections(d, e, com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode.mission));
            // What fills a pit or blocks the way has a name in its tooltip alone.
            String name = unit != null ? null : Units.name(d, e);
            if (name != null && !name.equals(facts(d, x, y, readout(kind(board, x, y))).get(Parts.LABEL))) {
                List<String> titled = new ArrayList<String>();
                titled.add(name);
                if (out.get(Parts.VITALS) != null) {
                    titled.addAll(out.get(Parts.VITALS));
                }
                out.put(Parts.VITALS, titled);
            }
        } else if (board.known(x, y)) {
            String cover = board.terrainCover(x, y);
            if (cover != null) {
                out.put(Parts.COVER, Arrays.asList(cover));
            }
        }
        List<String> ground = board.known(x, y) ? board.groundExplained(x, y) : new ArrayList<String>();
        // A foe that leaves corruption has it explained in its own tooltip.
        for (List<String> lines : out.values()) {
            for (String line : lines) {
                for (int i = ground.size() - 1; i >= 0; i--) {
                    if (line.startsWith(ground.get(i))) {
                        ground.remove(i);
                    }
                }
            }
        }
        out.put(Parts.GROUND_EXPLAINED, ground);
        return out;
    }
}
