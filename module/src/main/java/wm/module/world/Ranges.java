package wm.module.world;

import java.util.ArrayList;
import java.util.List;

import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.client.mission.PathfindingState;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.MissionMap;
import com.worldwalkergames.legacy.game.mission.model.Turns;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.Region;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.tags.TagUtil;

import wm.module.screens.BattleScreen;

/**
 * Where the foes can go: the area the game colours for one of them while its
 * portrait is pointed at, asked of a single tile for all that have a portrait.
 * The rules are AbilityFeedbackSystem.showMoveRange's, and the paths are the
 * game's own, which it drops whenever anything moves.
 */
public final class Ranges {
    private static final float ONE_ACTION = 1f;

    private Ranges() {
    }

    /** The foes whose area the tile is in, in the order of their portraits. */
    public static List<Entity> over(LegacyViewDependencies d, int x, int y) {
        List<Entity> out = new ArrayList<Entity>();
        for (Entity foe : BattleScreen.shown(d, false)) {
            if (covers(d, foe, x, y)) {
                out.add(foe);
            }
        }
        return out;
    }

    /** Whether the game would colour the tile for this one. */
    public static boolean covers(LegacyViewDependencies d, Entity e, int x, int y) {
        MissionMap map = MissionMap.in(d.entities);
        Turns turns = Turns.any(d.entities);
        Controlled controlled = Controlled.any(e);
        MapLocation at = MapLocation.any(e);
        Status status = Status.any(e);
        Effect move = status == null ? null : status.getBestAbility(Effect.Verb.MOVE);
        if (map == null || turns == null || controlled == null || at == null || move == null
                || !e.contains(Individual.class)) {
            return false;
        }
        PathfindingState paths = (PathfindingState) e.anyComponent(PathfindingState.class);
        if (paths == null) {
            paths = new PathfindingState();
            e.add(paths);
        }
        // On its own turn all it has left counts, on another's one action.
        boolean acting = turns.currentFactionId().equals(controlled.controllerFaction);
        if (acting) {
            paths.validate(map, move);
        } else {
            paths.validate(map, move, 2f);
        }
        boolean scenery = TagUtil.contains(move.info.tags, "moveEndAllowScenery");
        for (int i = 0; i < at.footprint.elements.size; i++) {
            Region.Element part = at.footprint.elements.get(i);
            int tx = x - part.dx;
            int ty = y - part.dy;
            if (paths.hasPath(tx, ty) && (acting || paths.getCost(tx, ty) <= ONE_ACTION)
                    && map.locationIsLegalToEndTurn(at, tx, ty, scenery)) {
                return true;
            }
        }
        return false;
    }
}
