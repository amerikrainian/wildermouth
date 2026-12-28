package wm.module.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.action.ability.AbilityMatcher;
import com.worldwalkergames.legacy.game.campaign.model.Site;
import com.worldwalkergames.legacy.game.common.ui.AbilityValidator;
import com.worldwalkergames.legacy.game.model.effect.Ability;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;

import wm.contracts.Dispatcher;
import wm.core.loc.Loc;
import wm.module.screens.AbilityNodes;
import wm.module.screens.Actors;

/**
 * The banners the game stands on a land and its sites for what could be done
 * there, worked out as its own renderer does, which draws only those in view.
 */
final class Banners {
    private static final int KEPT = 30; // frames: the heroes' ways are sought for each

    private static Object of;
    private static AbilityValidator validator;
    private static final Map<EID, List<String>> lands = new HashMap<EID, List<String>>();
    private static final Map<EID, Long> since = new HashMap<EID, Long>();

    private Banners() {
    }

    /** "Assault, plot fight", "Rebuild, unavailable": what waits to be begun on a land. */
    static List<String> of(LegacyViewDependencies d, OverlandTile tile) {
        if (of != d.entities) {
            of = d.entities;
            validator = new AbilityValidator(new AbilityMatcher(d.entities, new Random(), d.dataContext), d.entities,
                    AbilityValidator.Mode.siteJobs);
            lands.clear();
            since.clear();
        }
        Long then = since.get(tile.id());
        long now = Dispatcher.frameCount();
        if (then == null || now - then >= KEPT) {
            lands.put(tile.id(), look(d, tile));
            since.put(tile.id(), now);
        }
        return new ArrayList<String>(lands.get(tile.id()));
    }

    private static List<String> look(LegacyViewDependencies d, OverlandTile tile) {
        List<String> out = new ArrayList<String>();
        look(d, Status.any(tile), out);
        Array<Site> sites = Lands.scouted(tile) ? tile.filterContents(Site.class) : new Array<Site>();
        for (int i = 0; i < sites.size; i++) {
            look(d, Status.any(sites.get(i).entity()), out);
        }
        return out;
    }

    private static void look(LegacyViewDependencies d, Status place, List<String> out) {
        if (place == null) {
            return;
        }
        validator.generateAbilities(place, null, false, null, d.api);
        for (int i = 0; i < validator.allAbilities.size; i++) {
            AbilityValidator.AbilityPayload one = validator.allAbilities.get(i);
            PotentialAction action = one.potentialAction;
            // That a land can be scouted is in its being unscouted.
            if (one.isSuppressed || !action.show || "scoutTile".equals(action.getEffectId())) {
                continue;
            }
            List<String> parts = new ArrayList<String>();
            parts.add(AbilityNodes.name(d, action));
            parts.add(fight(d, action, place));
            // The lock's own banner has it in its name, "Locked: Assault Gayleland".
            boolean lock = action.getEffectId().startsWith("attackSiteLocked");
            parts.add(lock ? null : place.hasAspect("capstoneLocked") ? Loc.get("ui", "overland.locked")
                    : action.possible ? null : Loc.get("ui", "state.unavailable"));
            while (parts.remove(null)) {
                continue;
            }
            String said = Actors.join(parts);
            if (!out.contains(said)) {
                out.add(said);
            }
        }
    }

    // The gold and silver borders of the fights that carry the story on.
    private static String fight(LegacyViewDependencies d, PotentialAction action, Status place) {
        Ability.JobType type = action.effect.ability == null ? null : action.effect.ability.jobType;
        Status site = Status.byId(d.entities, action.getFirstEntity(Role.self));
        boolean last = type == Ability.JobType.capstone || "attackSite".equals(action.getEffectId()) && site != null
                && site.hasAspect("capstoneSite");
        return last ? Loc.get("ui", "overland.capstone")
                : type == Ability.JobType.keystone ? Loc.get("ui", "overland.keystone") : null;
    }
}
