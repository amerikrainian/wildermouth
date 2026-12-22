package wm.module.world;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.EntitiesCollection;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.client.mission.data.LastKnown;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.StateChangeHandler;
import com.worldwalkergames.legacy.game.action.ActionOutcomeSummary;
import com.worldwalkergames.legacy.game.api.ClientAPI;
import com.worldwalkergames.legacy.game.mission.event.StateChange;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.render.ui.ScalableTextRenderer;

import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.screens.Actors;

/**
 * What befalls a unit that the game's log says nothing of: that it died, was
 * healed, lost armor to no attack, was moved, or has an effect grow or wear
 * down. Each unit is compared with how it was once an action is over, so this
 * follows the log's own lines for it.
 */
final class UnitWatch {
    // Where the game's log begins to tell of effects, and where the text it floats over a unit does.
    private static final float LOGGED = 1.5f;
    private static final float LOGGED_STEP = 2f;
    private static final float SHOWN = 1f;
    private static final float SHOWN_STEP = 1.5f;
    private static final Pattern COUNT = Pattern.compile("(.*) \\((\\d+)\\)");

    private static final class Was {
        boolean alive;
        float injury;
        float shred;
        float wardingShred;
        int x;
        int y;
        final Map<String, Float> effects = new HashMap<String, Float>();
    }

    private EntitiesCollection of;
    private final Map<EID, Was> units = new HashMap<EID, Was>();
    private EID actor; // whose action is under way, or was last

    /** Every frame: while an action is under way nothing is compared. */
    List<String> tick(LegacyViewDependencies d) {
        StateChangeHandler handler = d.api == null ? null
                : Game.<StateChangeHandler>field(d.api, ClientAPI.class, "stateChangeHandler");
        ActionOutcomeSummary under = handler == null ? null
                : Game.<ActionOutcomeSummary>field(handler, StateChangeHandler.class, "outcomeSummary");
        if (under != null) {
            actor = under.roles == null ? null : under.roles.getFirstEntity(Role.self);
            return new ArrayList<String>();
        }
        return compare(d, null);
    }

    /** done: the action just over, whose own lines have been said; or null. */
    List<String> compare(LegacyViewDependencies d, ActionOutcomeSummary done) {
        if (d.entities != of) {
            of = d.entities;
            units.clear();
        }
        if (done != null) {
            actor = done.roles == null ? null : done.roles.getFirstEntity(Role.self);
        }
        Set<String> out = new LinkedHashSet<String>();
        Board board = Board.of(d);
        for (Individual one : d.entities.components(Individual.class)) {
            Entity e = one.entity();
            Status s = Status.any(e);
            MapLocation at = MapLocation.any(e);
            if (s == null || at == null || e.contains(LastKnown.class)) {
                units.remove(e.id); // out of sight: how it comes back is no news of now
                continue;
            }
            Was was = units.get(e.id);
            if (was != null && same(was, s, at)) {
                continue;
            }
            if (was != null) {
                String who = Actors.clean(d.gameStrings.shortName(d.entities, e));
                if (who != null) {
                    changes(out, d, board, e, s, at, was, who, done);
                }
            }
            units.put(e.id, now(s, at));
        }
        actor = null;
        return new ArrayList<String>(out);
    }

    private void changes(Set<String> out, LegacyViewDependencies d, Board board, Entity e, Status s, MapLocation at,
            Was was, String who, ActionOutcomeSummary done) {
        if (!s.isAlive()) {
            if (was.alive) {
                out.add(Loc.get("ui", "event.died", "who", who));
            }
            return;
        }
        int healed = Math.round(was.injury - s.getRawStat(Stats.INJURY));
        if (healed > 0) {
            out.add(Loc.get("ui", "event.healed", "who", who, "n", healed));
        }
        ActionOutcomeSummary.EntityPrediction told = done == null ? null : done.entitySummaries.get(e.id);
        int shred = Math.round(s.getRawStat(Stats.SHRED) - was.shred - (told == null ? 0 : told.minShred));
        int warding = Math.round(s.getRawStat(Stats.WARDING_SHRED) - was.wardingShred
                - (told == null ? 0 : told.minWardingShred));
        if (shred > 0) {
            out.add(Loc.get("ui", "event.took", "who", who, "what", Loc.get("ui", "event.shred", "n", shred)));
        }
        if (warding > 0) {
            out.add(Loc.get("ui", "event.took", "who", who, "what",
                    Loc.get("ui", "event.warding_shred", "n", warding)));
        }
        // The player's own moves are no news to them; foes' are told as they come to rest.
        boolean moved = was.x != at.x || was.y != at.y;
        if (moved && board != null && Units.mine(d, e) && (!Units.myTurn(d) || actor != null && !actor.equals(e.id))) {
            Board.Spot spot = board.spot(at);
            out.add(Loc.get("ui", "event.moved", "who", who, "where", board.coords(spot.x, spot.y)));
        }
        for (AspectInstance effect : s.aspects.values()) {
            Float before = was.effects.get(effect.aspect.id);
            if (before == null || before != effect.value) {
                effect(out, d, s, who, effect.aspect.id, before, effect.value);
            }
        }
        for (Map.Entry<String, Float> before : was.effects.entrySet()) {
            if (!s.aspects.containsKey(before.getKey())) {
                effect(out, d, s, who, before.getKey(), before.getValue(), null);
            }
        }
    }

    // "Koligan Poisoned 2.": how much of it there now is. One that comes or goes whole is mostly in the log.
    private static void effect(Set<String> out, LegacyViewDependencies d, Status s, String who, String id, Float before,
            Float after) {
        StateChange.AspectChanged change = new StateChange.AspectChanged();
        change.entityId = s.id();
        change.aspectId = id;
        change.isNew = before == null;
        change.removed = after == null;
        change.oldValue = before == null ? 0f : before;
        change.newValue = after == null ? 0f : after;
        ScalableTextRenderer.TextParams shown = d.gameStrings.getAspectChangedText(s, change, SHOWN, SHOWN_STEP,
                new StringBuilder(), d.entities, null);
        String text = shown == null || shown.text == null ? null : Actors.clean(shown.text);
        if (text == null || text.length() < 2 || text.contains("**")) {
            return;
        }
        boolean more = text.charAt(0) == '+';
        String name = text.substring(1);
        Matcher count = COUNT.matcher(name);
        if (count.matches()) {
            if (!change.isNew || !"1".equals(count.group(2))) {
                out.add(Loc.get("ui", "event.effect", "who", who, "what", count.group(1), "n", count.group(2)));
                return;
            }
            name = count.group(1);
        }
        if ((change.isNew || change.removed) && !d.gameStrings.shouldShowAspectChange(change, LOGGED, LOGGED_STEP)) {
            out.add(Loc.get("ui", more ? "event.gained" : "event.lost_effect", "who", who, "what", name));
        }
    }

    private static boolean same(Was was, Status s, MapLocation at) {
        if (was.alive != s.isAlive() || was.x != at.x || was.y != at.y || was.injury != s.getRawStat(Stats.INJURY)
                || was.shred != s.getRawStat(Stats.SHRED) || was.wardingShred != s.getRawStat(Stats.WARDING_SHRED)
                || was.effects.size() != s.aspects.size()) {
            return false;
        }
        for (AspectInstance effect : s.aspects.values()) {
            Float before = was.effects.get(effect.aspect.id);
            if (before == null || before != effect.value) {
                return false;
            }
        }
        return true;
    }

    private static Was now(Status s, MapLocation at) {
        Was is = new Was();
        is.alive = s.isAlive();
        is.injury = s.getRawStat(Stats.INJURY);
        is.shred = s.getRawStat(Stats.SHRED);
        is.wardingShred = s.getRawStat(Stats.WARDING_SHRED);
        is.x = at.x;
        is.y = at.y;
        for (AspectInstance effect : s.aspects.values()) {
            is.effects.put(effect.aspect.id, effect.value);
        }
        return is;
    }
}
