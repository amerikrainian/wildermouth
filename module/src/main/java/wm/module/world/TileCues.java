package wm.module.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.mission.model.Door;
import com.worldwalkergames.legacy.game.mission.model.Hazard;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.mission.model.TerrainTile;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.Faction;
import com.worldwalkergames.legacy.game.model.GridMapBase;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.sound.Cue;

/**
 * What a tile sounds like, from what {@link Board} says of it. The game marks
 * unlike things alike, a whirl of shards as guarded ground, so a region's id
 * and whose it is come before its mark.
 */
public final class TileCues {
    private static final Set<String> COMING = set("DRAUVEN_FIREBALL_PREPARED", "ENEMY_SPAWN");
    private static final Set<String> REACTS = set("THREATEN", "THREATEN_SECONDARY", "AMBUSH_TILE_ENEMY",
            "TRAPPED_TILE_ENEMY");
    // The heroes', unless a foe is known to have laid them: a trap on the ground is of no side.
    private static final Set<String> LAID = set("ATTACK_RANGE", "AMBUSH_TILE", "TRAPPED_TILE", "ICE_TRAP");
    private static final Set<String> AURAS = set("FRIENDLY_EFFECT_RANGE", "INSPIRATION", "SPIRITBLADE");
    private static final Set<String> GOALS = set("TUTORIAL_GOAL", "TUTORIAL_GOAL_TILE", "TUTORIAL_GOAL_UNIT");
    // Marked as friendly auras, but they strike foes who come near.
    private static final Set<String> STRIKING = set("indignanceRegion", "shySwipesRegion");
    private static final Set<String> HARMFUL = set("shardnadoRegion", "fireRegion", "poisonRegion", "acidRegion",
            "corruptionRegion");

    private final Board board;
    private final int x;
    private final int y;
    private final EID side;
    private final List<Cue> out = new ArrayList<Cue>();

    private TileCues(Board board, int x, int y) {
        this.board = board;
        this.x = x;
        this.y = y;
        LocalPlayer me = LocalPlayer.any(board.d.entities);
        this.side = me == null || me.participant == null ? null : me.participant.factionId;
    }

    /** All that is true of the tile; {@link Cue#played} picks what is heard. */
    public static List<Cue> of(Board board, int x, int y) {
        TileCues cues = new TileCues(board, x, y);
        cues.out.add(cues.base());
        cues.overlays();
        cues.aim();
        return cues.out;
    }

    private static Set<String> set(String... of) {
        return new HashSet<String>(Arrays.asList(of));
    }

    // ---- what it is ----

    private Cue base() {
        TerrainTile tile = board.map.getTile(x, y);
        if (tile == null) {
            return Cue.WALL;
        }
        if (!board.known(x, y)) {
            return Cue.UNEXPLORED;
        }
        Entity unit = board.unit(x, y);
        if (unit != null) {
            return whose(unit);
        }
        Entity door = board.door(x, y);
        if (door != null) {
            return Door.of(door).open ? Cue.DOOR_OPEN : Cue.DOOR_CLOSED;
        }
        if (tile.walkable()) {
            return Cue.FLOOR;
        }
        Entity scenery = board.standing(x, y, StaticScenery.class);
        boolean named = scenery != null && board.named(scenery);
        switch (tile.type) {
            case WALL:
            case PIT_WALL:
                return named ? cover() : Cue.WALL;
            case SCENERY_WALL:
                return named ? cover() : Cue.WALL;
            case FENCE:
            case SCENERY_FENCE:
                return named ? cover() : Cue.BARRIER;
            case PIT:
                return Cue.PIT;
            default:
                return scenery != null ? cover() : tile.blocksVision() ? Cue.WALL : Cue.BARRIER;
        }
    }

    private Cue whose(Entity unit) {
        if (Units.mine(board.d, unit)) {
            return Cue.HERO;
        }
        EID theirs = Controlled.getFactionId(unit);
        if (theirs == null || theirs.equals(side)) {
            return Cue.ALLY;
        }
        // The game's health bars take a rescued villager for a foe: another side is not always the other side.
        Entity e = board.d.entities.entity(theirs);
        Faction faction = e == null ? null : (Faction) e.anyComponent(Faction.class);
        return faction != null && (faction.role == Faction.FactionRole.BYSTANDER_ALLY
                || faction.role == Faction.FactionRole.HERO) ? Cue.ALLY : Cue.ENEMY;
    }

    // The best that stands there, as the game's own CoverCalculator takes it.
    private Cue cover() {
        Cue best = Cue.SCENERY_NONE;
        Array<Entity> all = board.map.getPhysicallyPresentEntities(x, y, StaticScenery.class);
        for (int i = 0; i < all.size; i++) {
            Status status = Status.any(all.get(i));
            if (status == null || status.hasAspect("noCover")) {
                continue;
            }
            if (status.hasAspect("goodCover")) {
                return Cue.SCENERY_GOOD;
            }
            best = Cue.SCENERY_SOME;
        }
        return best;
    }

    // ---- what lies on it ----

    private void overlays() {
        boolean known = board.known(x, y);
        GridMapBase.GridEntry entry = board.map.tiles.get(x, y);
        if (entry != null) {
            for (GridMapBase.RegionEntry region : entry.regions) {
                Cue cue = overlay(region, known);
                if (cue != null) {
                    out.add(cue);
                }
            }
        }
        if (known) {
            Entity hazard = board.standing(x, y, Hazard.class);
            Entity scenery = board.standing(x, y, StaticScenery.class);
            if (hazard != null) {
                out.add(Cue.HARMFUL_GROUND);
            }
            if (hazard != null && Board.interfused(Status.any(hazard))
                    || scenery != null && Board.interfused(Status.any(scenery))) {
                out.add(Cue.INTERFUSED);
            }
        }
        if (board.escape(x, y)) {
            out.add(Cue.ESCAPE_ZONE);
        }
        for (Board.Mark mark : board.marks()) {
            if (mark.at == null ? mark.tile.x == x && mark.tile.y == y : mark.at.has(x, y)) {
                out.add(mark.spawn ? Cue.INCOMING : Cue.GOAL);
            }
        }
        if (board.shownUnexplored(x, y) != null) {
            out.add(Cue.REWARD);
        }
    }

    private Cue overlay(GridMapBase.RegionEntry entry, boolean known) {
        String id = entry.region.id;
        String mark = entry.region.feedbackType;
        EID laid = laidBy(entry);
        boolean ours = laid != null && laid.equals(side);
        if (HARMFUL.contains(id) || known && board.groundName(entry.region) != null) {
            if (!known && mark == null) {
                return null; // the game shows nothing of it yet
            }
            // Corruption and the like leave the side that laid them alone.
            return Board.KIND_GROUND.contains(id) ? Cue.HELPFUL_GROUND
                    : ours && entry.region.associatedFaction != null ? Cue.OWN_TRAP : Cue.HARMFUL_GROUND;
        }
        if (mark == null || "doorRegion".equals(id)) {
            return null;
        }
        if (GOALS.contains(mark)) {
            return Cue.GOAL;
        }
        if (Board.REACH.contains(mark)) {
            return Cue.USABLE_SPOT;
        }
        boolean around = Board.AROUND.contains(mark) || "dismalAuraFeedbackRegion".equals(id);
        if (around && entry.mapLocation.has(x, y)) {
            return null; // on the one it is around
        }
        if ("dismalAuraFeedbackRegion".equals(id)) {
            return Cue.ENEMY_REACTION; // marked as an attack about to land, but always there
        }
        if (COMING.contains(mark)) {
            return Cue.INCOMING;
        }
        if (REACTS.contains(mark)) {
            return Cue.ENEMY_REACTION;
        }
        if (LAID.contains(mark) || STRIKING.contains(id)) {
            return ours || laid == null ? Cue.OWN_TRAP : Cue.ENEMY_REACTION;
        }
        // A foe's aura helps foes: nothing happens to a hero for standing in it.
        return AURAS.contains(mark) && ours ? Cue.HELPFUL_GROUND : null;
    }

    // Null for what is of no side.
    private static EID laidBy(GridMapBase.RegionEntry entry) {
        if (entry.region.associatedFaction != null) {
            return entry.region.associatedFaction;
        }
        Entity by = entry.mapLocation.entity();
        return by == null ? null : Controlled.getFactionId(by);
    }

    // ---- what can be done there ----

    private void aim() {
        int cost = board.moveCost(x, y);
        if (cost > 0) {
            out.add(cost == 1 ? Cue.REACH_ONE : Cue.REACH_MORE);
        } else if (board.aimedAt(x, y)) {
            out.add(Cue.TARGET);
        }
    }
}
