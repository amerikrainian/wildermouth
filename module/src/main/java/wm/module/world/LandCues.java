package wm.module.world;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.campaign.components.TileBorderSegment;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Job;
import com.worldwalkergames.legacy.game.campaign.model.Site;
import com.worldwalkergames.legacy.game.campaign.model.Threat;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;

import wm.core.sound.Cue;

/**
 * What a stop on the campaign's map sounds like, from what {@link Lands} says
 * of it: what it is, then the worst that threatens it, then the heroes there
 * and the first of what else is, then whether what is aimed can be used on it.
 */
public final class LandCues {
    private LandCues() {
    }

    public static List<Cue> of(LegacyViewDependencies d, EID id) {
        List<Cue> out = new ArrayList<Cue>();
        TileBorderSegment border = TileBorderSegment.byId(d.entities, id);
        OverlandTile tile = border != null ? null : OverlandTile.byId(d.entities, id);
        Entity e = d.entities.entity(id);
        if (e == null || border == null && tile == null) {
            return out;
        }
        add(out, border != null ? base(border) : base(tile));
        add(out, tile == null || !tile.biome.passable ? null : danger(d, tile));
        boolean heroes = tile != null && tile.biome.passable && tile.countContents(Hero.class) > 0;
        add(out, heroes ? Cue.HERO : null);
        // They stand where they work, so neither hides the other; that a site is there can wait.
        Cue place = place(d, e, tile);
        add(out, heroes && place == Cue.SITE ? null : place);
        add(out, aimedAt(d, id) ? Cue.TARGET : null);
        return out;
    }

    private static void add(List<Cue> out, Cue cue) {
        if (cue != null) {
            out.add(cue);
        }
    }

    // ---- what it is ----

    private static Cue base(TileBorderSegment border) {
        switch (border.borderType) {
            case river:
                return Cue.RIVER;
            case riverWithBridge:
                return Cue.BRIDGE;
            case mountainRange:
                return Cue.MOUNTAIN_RANGE;
            case mountainWithPass:
                return Cue.MOUNTAIN_PASS;
            default:
                return null;
        }
    }

    private static Cue base(OverlandTile tile) {
        if (tile.biome.passable && !Lands.scouted(tile)) {
            return Cue.UNEXPLORED; // no one can go through it, whatever grows there
        }
        switch (tile.biome) {
            case grassland:
                return Cue.GRASSLAND;
            case forestConiferous:
                return Cue.PINE_FOREST;
            case forestDeciduous:
                return Cue.BROADLEAF_FOREST;
            case hills:
                return Cue.HIGHLAND;
            case swamp:
                return Cue.WETLAND;
            case mountains:
                return Cue.MOUNTAINS;
            case lake:
            case ocean:
                return Cue.OPEN_WATER;
            default:
                return null;
        }
    }

    // ---- what threatens it ----

    private static Cue danger(LegacyViewDependencies d, OverlandTile tile) {
        Lands.March march = Lands.march(d, tile);
        if (march != Lands.March.none) {
            return march == Lands.March.here ? Cue.INCURSION_HERE
                    : march == Lands.March.next ? Cue.INCOMING : Cue.INCURSION_ROUTE;
        }
        if (tile.countContents(Threat.class) > 0) {
            return Cue.ENEMY;
        }
        if (Status.of(tile).hasAnyAspect("infestedTile")) {
            return Cue.INFESTED;
        }
        return tile.condition != null && tile.condition != OverlandTile.Condition.normal ? Cue.HARMFUL_GROUND : null;
    }

    // ---- what is there for the player ----

    private static Cue place(LegacyViewDependencies d, Entity e, OverlandTile tile) {
        if (tile != null && Lands.goals(d).containsKey(tile.id())) {
            return Cue.GOAL;
        }
        boolean open = tile != null && tile.biome.passable;
        List<Status> on = new ArrayList<Status>();
        on.add(Status.any(e));
        Array<Site> sites = open && Lands.scouted(tile) ? tile.filterContents(Site.class) : new Array<Site>();
        for (int i = 0; i < sites.size; i++) {
            on.add(Status.any(sites.get(i).entity()));
        }
        boolean work = false;
        for (Status status : on) {
            for (int i = 0; status != null && i < status.activeActions.size; i++) {
                Entity action = d.entities.entity(status.activeActions.get(i));
                if (action != null && action.contains(Event.class)) {
                    return Cue.EVENT_WAITING;
                }
                work |= action != null && action.contains(Job.class);
            }
        }
        return work ? Cue.WORK_UNDER_WAY : sites.size > 0 ? Cue.SITE : null;
    }

    // ---- what is being aimed ----

    private static boolean aimedAt(LegacyViewDependencies d, EID id) {
        UISelectionState s = UISelectionState.any(d.entities);
        if (s == null || s.getSelectedAction() == null || s.targetMode != UISelectionState.AbilityTargetMode.MAP) {
            return false;
        }
        PotentialAction.Target choosing = s.getChoosingTarget();
        for (int i = 0; choosing != null && i < choosing.matches.size; i++) {
            Action.ActionTarget match = choosing.matches.get(i);
            OverlandTile at = match.bestTile(d.entities);
            if (id.equals(match.entityId) || at != null && id.equals(at.id())) {
                return true;
            }
        }
        return false;
    }
}
