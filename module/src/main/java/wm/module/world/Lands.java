package wm.module.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.components.TileBorderSegment;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Job;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.Party;
import com.worldwalkergames.legacy.game.campaign.model.Site;
import com.worldwalkergames.legacy.game.campaign.model.Threat;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;
import com.worldwalkergames.legacy.game.world.model.TileContents;

import wm.core.loc.Loc;
import wm.module.screens.Actors;

/** The overland map in words: its lands, the borders between them, and who is where. */
public final class Lands {
    private Lands() {
    }

    /**
     * The land lying that way from here, or the border to build on between
     * them: the nearest bearing within the game's own tolerance. Null where
     * nothing lies that way.
     */
    public static EID toward(LegacyViewDependencies d, EID from, Vector2 way) {
        TileBorderSegment segment = TileBorderSegment.byId(d.entities, from);
        if (segment != null) {
            EID best = null;
            float bestDot = 0.3f;
            for (OverlandTile side : new OverlandTile[] {segment.getTileA(), segment.getTileB()}) {
                float dot = bearing(segment.getNavPoint(), side.nodeLocation, way);
                if (side.inPlay && dot > bestDot) {
                    bestDot = dot;
                    best = side.id();
                }
            }
            return best;
        }
        OverlandTile tile = OverlandTile.best(d.entities, from);
        if (tile == null) {
            return null;
        }
        OverlandTile.Border best = null;
        float bestDot = 0.3f;
        for (int i = 0; i < tile.edges.size; i++) {
            OverlandTile.Border edge = tile.edges.get(i);
            if (edge.neighbor == null || !edge.neighborInPlay || edge.neighborBiome == null) {
                continue;
            }
            float dot = bearing(tile.nodeLocation, edge.getNavPoint(), way);
            if (dot > bestDot) {
                bestDot = dot;
                best = edge;
            }
        }
        if (best == null) {
            return null;
        }
        TileBorderSegment between = best.isSelectable()
                ? TileBorderSegment.find(d.entities, tile.id(), best.neighbor) : null;
        return between != null ? between.id() : best.neighbor;
    }

    private static float bearing(Vector2 from, Vector2 to, Vector2 way) {
        return way.dot(new Vector2(to).sub(from).nor());
    }

    private static boolean scouted(OverlandTile tile) {
        return tile.getVisibilityState(null) == TileContents.TileVisibility.visible;
    }

    /** What the game's goals point out on its map: the land, and the goal's name. */
    public static Map<EID, String> goals(LegacyViewDependencies d) {
        Map<EID, String> out = new HashMap<EID, String>();
        for (Objective goal : Objective.all(d.entities)) {
            if (goal.type != GameType.CAMPAIGN || !(goal.visible || goal.feedbackVisibleAnyway)) {
                continue;
            }
            for (int i = 0; i < goal.feedback.size; i++) {
                Objective.Feedback mark = goal.feedback.get(i);
                Array<Action.ActionTarget> targets = mark.overland == null ? null : goal.targets.getAll(mark.role);
                for (int t = 0; targets != null && t < targets.size; t++) {
                    OverlandTile at = targets.get(t).bestTile(d.entities);
                    if (at != null) {
                        out.put(at.id(), Actors.clean(d.gameStrings.objectiveName(d.entities, goal)));
                    }
                }
            }
        }
        return out;
    }

    /** Worth a place in the list: something stands there, someone is there, or it waits to be scouted. */
    public static boolean noteworthy(OverlandTile tile) {
        return tile.biome.passable && (!scouted(tile) || tile.countContents(Site.class) > 0
                || tile.countContents(Threat.class) > 0 || tile.countContents(Hero.class) > 0);
    }

    /** One line: the land's name, what is known of it, its sites, foes and heroes. */
    public static String line(LegacyViewDependencies d, EID id) {
        Entity e = d.entities.entity(id);
        if (e == null) {
            return null;
        }
        GameStrings strings = d.gameStrings;
        List<String> parts = new ArrayList<String>();
        parts.add(Units.name(d, e));
        OverlandTile tile = OverlandTile.any(e);
        String goal = tile == null ? null : goals(d).get(tile.id());
        if (goal != null) {
            parts.add(Loc.get("ui", "event.goal", "goal", goal));
        }
        if (tile != null && tile.biome.passable) {
            switch (tile.condition) {
                case flooded:
                    parts.add(Actors.clean(strings.ui("entityTip.floodedTile")));
                    break;
                case onFire:
                    parts.add(Actors.clean(strings.ui("entityTip.onFireTile")));
                    break;
                case desolate:
                    parts.add(Actors.clean(strings.ui("entityTip.desolateTile")));
                    break;
                default:
            }
            if (!scouted(tile)) {
                parts.add(Loc.get("ui", "overland.unscouted"));
            } else {
                sites(d, tile, parts);
            }
            Array<Threat> threats = tile.filterContents(Threat.class);
            for (int i = 0; i < threats.size; i++) {
                if (threats.get(i).inhabitingSite == null || !scouted(tile)) {
                    parts.add(Units.name(d, threats.get(i).entity()));
                }
            }
            if (Status.of(tile).hasAnyAspect("infestedTile")) {
                parts.add(Loc.get("ui", "overland.infested"));
            }
            if (Status.of(tile).hasAnyAspect("incursionMovingHere")) {
                parts.add(Loc.get("ui", "overland.incursion"));
            }
            Array<Hero> heroes = tile.filterContents(Hero.class);
            for (int i = 0; i < heroes.size; i++) {
                parts.add(Actors.clean(strings.shortName(d.entities, heroes.get(i).entity())));
            }
        }
        actions(d, Status.any(e), parts);
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }

    private static void sites(LegacyViewDependencies d, OverlandTile tile, List<String> parts) {
        Array<Site> sites = tile.filterContents(Site.class);
        for (int i = 0; i < sites.size; i++) {
            Site site = sites.get(i);
            String name = Units.name(d, site.entity());
            if (!parts.contains(name)) {
                parts.add(name);
            }
            Threat threat = site.lurkingThreat == null ? null : Threat.byId(d.entities, site.lurkingThreat);
            if (threat != null) {
                parts.add(Actors.clean(d.gameStrings.ui("characterTip.occupiedSite",
                        d.gameStrings.bestName(d.entities, threat))));
            }
            actions(d, Status.any(site.entity()), parts);
        }
    }

    // The work under way and the events waiting on a land or site.
    private static void actions(LegacyViewDependencies d, Status status, List<String> parts) {
        for (int i = 0; status != null && i < status.activeActions.size; i++) {
            Entity action = d.entities.entity(status.activeActions.get(i));
            if (action != null && (action.contains(Event.class) || action.contains(Job.class))) {
                parts.add(Units.name(d, action));
            }
        }
    }

    /** The game's tooltip for it, a line each. */
    public static List<String> details(LegacyViewDependencies d, EID id) {
        Entity e = d.entities.entity(id);
        return e == null ? new ArrayList<String>() : Units.tooltip(d, e, EntityTooltip.Mode.overland);
    }

    /** A hero on the map: name, class, vitals, what they are about, where. */
    public static String hero(LegacyViewDependencies d, Entity hero) {
        Status status = Status.of(hero);
        List<String> parts = new ArrayList<String>();
        parts.add(Units.name(d, hero));
        parts.add(Actors.clean(d.gameStrings.occupation(status, false, 0)));
        parts.addAll(Units.vitals(d, status));
        Party party = Party.findPartyForMember(d.entities, hero.id);
        Job job = party == null || party.jobId == null ? null : Job.byId(d.entities, party.jobId);
        if (job != null) {
            parts.add(Actors.clean(d.gameStrings.getJobCurrentTask(d.entities, job.effect, job.choices)));
        }
        OverlandTile at = OverlandTile.best(d.entities, hero);
        if (at != null) {
            parts.add(Units.name(d, at.entity()));
        }
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }
}
