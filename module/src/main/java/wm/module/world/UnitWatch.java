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
import com.worldwalkergames.legacy.game.mission.data.FigureAnimationState;
import com.worldwalkergames.legacy.game.mission.data.Script;
import com.worldwalkergames.legacy.game.mission.event.StateChange;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.mission.FloatingText;
import com.worldwalkergames.legacy.render.ui.ScalableTextRenderer;

import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.screens.Actors;
import wm.module.screens.EventParts;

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
        int shield;
        int armor; // temporary, as is the warding
        int warding;
        int x;
        int y;
        final Map<String, Float> effects = new HashMap<String, Float>();
    }

    private EntitiesCollection of;
    private final Map<EID, Was> units = new HashMap<EID, Was>();
    private final Map<EID, Float> told = new HashMap<EID, Float>(); // damage the log gave since the last look
    private int quiet;
    private static final int SETTLED = 15; // frames: an action's lines come some after what it did
    private EID actor; // whose action is under way, or was last
    private boolean ours; // this player asked for something since the last look, and not another at the same table

    /**
     * The name of an effect the game floats over a unit: "Poison", by damage
     * no one dealt it, and told with that; or "Golden Shield (2 Blocked)", on
     * an attack, and then a line of its own. So too the name of an ability:
     * the log leaves out one that harms no one and changes little, "Talonjacks".
     */
    private static final class Cause {
        final EID over;
        final String text;
        final boolean used; // the action under way, and not something it set off
        final ActionOutcomeSummary under; // that action, or null for none
        boolean gone; // from the screen: what it did to the unit is shown before that, if anything is
        boolean told;

        Cause(EID over, String text, boolean used, ActionOutcomeSummary under) {
            this.under = under;
            this.over = over;
            this.text = text;
            this.used = used;
        }
    }

    static final String CAUSE = "ui.effectNameText";
    static final String ABILITY = "ui.abilityUseText";
    private final Map<FloatingText, Cause> causes = new java.util.IdentityHashMap<FloatingText, Cause>();

    private void causes(LegacyViewDependencies d, ActionOutcomeSummary under) {
        Set<FloatingText> up = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<FloatingText, Boolean>());
        for (FloatingText text : d.entities.components(FloatingText.class)) {
            up.add(text);
            if (text.associatedPuppet == null || text.params == null || causes.containsKey(text)) {
                continue;
            }
            List<String> scripts = scripts(text);
            if (scripts.contains(CAUSE) || scripts.contains(ABILITY)) {
                String said = Actors.clean(text.params.text);
                causes.put(text, new Cause(text.associatedPuppet, said, scripts.contains(ABILITY) && said != null
                        && under != null && said.equals(name(d, under)), under));
            }
        }
        for (java.util.Iterator<Map.Entry<FloatingText, Cause>> i = causes.entrySet().iterator(); i.hasNext();) {
            Map.Entry<FloatingText, Cause> e = i.next();
            e.getValue().gone = !up.contains(e.getKey());
            if (e.getValue().told && e.getValue().gone) {
                i.remove();
            }
        }
    }

    static String name(LegacyViewDependencies d, ActionOutcomeSummary action) {
        return Actors.clean(d.gameStrings.abilityLongNameById(action.effectId, d.entities, action.roles));
    }

    /** The log tells of this one: its name is not to be told again. */
    void logged(LegacyViewDependencies d, ActionOutcomeSummary action) {
        EID self = action.roles == null ? null : action.roles.getFirstEntity(Role.self);
        String name = name(d, action);
        for (Cause cause : causes.values()) {
            cause.told |= cause.over.equals(self) && cause.text != null && cause.text.equals(name);
        }
    }

    // By the ids of the scripts that draw it.
    static List<String> scripts(FloatingText text) {
        List<String> out = new ArrayList<String>();
        FigureAnimationState shown = FigureAnimationState.any(text.entity());
        for (Script script : shown == null ? new com.badlogic.gdx.utils.Array<Script>() : shown.getScripts()) {
            out.add(script.id);
        }
        return out;
    }

    private String cause(EID of) {
        for (Cause cause : causes.values()) {
            if (cause.over.equals(of) && !cause.told && !cause.used) {
                cause.told = true;
                return cause.text;
            }
        }
        return null;
    }

    // Those nothing was told with, once nothing can be: they have gone and the game has no more to show, which it
    // may hold back for a dialog, or the action they came of is done.
    private void alone(Set<Happening> out, LegacyViewDependencies d, ActionOutcomeSummary done) {
        com.worldwalkergames.legacy.game.common.StoryQueue queue =
                com.worldwalkergames.legacy.game.common.StoryQueue.any(d.entities);
        boolean over = (queue == null || queue.isEmpty()) && d.popUpManager.isEmpty();
        for (Cause cause : causes.values()) {
            if (cause.told || !(cause.gone && over) && !(cause.used && done == null) && (done == null || cause.under != done)) {
                continue;
            }
            cause.told = true;
            Entity e = d.entities.entity(cause.over);
            String who = e == null || !e.contains(Individual.class) ? null
                    : Actors.clean(d.gameStrings.shortName(d.entities, e));
            if (who != null && cause.text != null && cause.used) {
                out.add(Happening.of(d, EventParts.ABILITY, e, Actors.clean(d.gameStrings.presentation(d.entities,
                        com.worldwalkergames.legacy.game.action.RoleMap.with(Role.self, e.id),
                        "console.genericAbilityUse", cause.text))));
            } else if (who != null && cause.text != null) {
                out.add(Happening.of(d, EventParts.DETAIL, e,
                        Loc.get("ui", "event.detail", "who", who, "what", cause.text)));
            }
        }
    }

    /** Every frame: while an action is under way nothing is compared. */
    List<Happening> tick(LegacyViewDependencies d) {
        ours |= d.api != null && Boolean.TRUE.equals(Game.<Boolean>field(d.api, ClientAPI.class, "isWaiting"));
        StateChangeHandler handler = d.api == null ? null
                : Game.<StateChangeHandler>field(d.api, ClientAPI.class, "stateChangeHandler");
        ActionOutcomeSummary under = handler == null ? null
                : Game.<ActionOutcomeSummary>field(handler, StateChangeHandler.class, "outcomeSummary");
        causes(d, under);
        if (under != null) {
            actor = under.roles == null ? null : under.roles.getFirstEntity(Role.self);
            quiet = 0;
            return new ArrayList<Happening>();
        }
        return d.entities == of && ++quiet < SETTLED ? new ArrayList<Happening>() : compare(d, null);
    }

    /** done: the action just over, whose own lines have been said; or null. */
    List<Happening> compare(LegacyViewDependencies d, ActionOutcomeSummary done) {
        if (d.entities != of) {
            of = d.entities;
            units.clear();
            causes.clear();
        }
        if (done != null) {
            actor = done.roles == null ? null : done.roles.getFirstEntity(Role.self);
        }
        Set<Happening> out = new LinkedHashSet<Happening>();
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
        alone(out, d, done);
        actor = null;
        ours = false;
        quiet = 0;
        told.clear();
        return new ArrayList<Happening>(out);
    }

    /** The log has told of damage done outside any action. */
    void told(StateChange.StatusChange change) {
        if (change.damage != null) {
            Float before = told.get(change.entityId);
            told.put(change.entityId, change.damage + (before == null ? 0f : before));
        }
    }

    private void changes(Set<Happening> out, LegacyViewDependencies d, Board board, Entity e, Status s, MapLocation at,
            Was was, String who, ActionOutcomeSummary done) {
        if (!s.isAlive()) {
            if (was.alive) {
                out.add(Happening.of(d, EventParts.DEATH, e, Loc.get("ui", "event.died", "who", who)));
            }
            return;
        }
        int healed = Math.round(was.injury - s.getRawStat(Stats.INJURY));
        if (healed > 0) {
            String cause = cause(e.id);
            out.add(Happening.of(d, EventParts.HEALING, e, cause == null
                    ? Loc.get("ui", "event.healed", "who", who, "n", healed)
                    : Loc.get("ui", "event.healed_by", "who", who, "n", healed, "what", cause)));
        }
        ActionOutcomeSummary.EntityPrediction by = done == null ? null : done.entitySummaries.get(e.id);
        Float logged = told.get(e.id);
        int damage = Math.round(s.getRawStat(Stats.INJURY) - was.injury - (by == null ? 0 : by.minDamage)
                - (logged == null ? 0 : logged));
        if (damage > 0) {
            out.add(Happening.of(d, EventParts.DAMAGE, e, Loc.get("ui", "event.took", "who", who, "what",
                    because(e, Loc.get("ui", "event.damage", "n", damage)))));
        }
        protection(out, d, e, s, was, who, by, by != null && by.minDamage > 0 || logged != null || damage > 0);
        int shred = Math.round(s.getRawStat(Stats.SHRED) - was.shred - (by == null ? 0 : by.minShred));
        int warding = Math.round(s.getRawStat(Stats.WARDING_SHRED) - was.wardingShred
                - (by == null ? 0 : by.minWardingShred));
        if (shred > 0) {
            out.add(Happening.of(d, EventParts.DAMAGE, e,
                    Loc.get("ui", "event.took", "who", who, "what",
                            because(e, Loc.get("ui", "event.shred", "n", shred)))));
        }
        if (warding > 0) {
            out.add(Happening.of(d, EventParts.DAMAGE, e, Loc.get("ui", "event.took", "who", who, "what",
                    because(e, Loc.get("ui", "event.warding_shred", "n", warding)))));
        }
        // The player's own moves are no news to them, another player's are; foes' are told as they come to rest.
        boolean moved = was.x != at.x || was.y != at.y;
        if (moved && board != null && Units.mine(d, e) && (!Units.myTurn(d) || !ours && d.api.isMultiplayer() || actor != null && !actor.equals(e.id))) {
            Board.Spot spot = board.spot(at);
            out.add(Happening.of(d, EventParts.MOVE, e,
                    EventParts.moved(who, Board.way(was.x, was.y, at.x, at.y),
                            java.util.Collections.singletonList(board.coords(spot.x, spot.y)))));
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

    private String because(Entity e, String what) {
        String cause = cause(e.id);
        return cause == null ? what : Actors.join(java.util.Arrays.asList(what, cause));
    }

    /** hurt: damage was told of already, and may count what temporary health took of it. */
    private void protection(Set<Happening> out, LegacyViewDependencies d, Entity e, Status s, Was was, String who,
            ActionOutcomeSummary.EntityPrediction by, boolean hurt) {
        int shield = Units.shield(s) - was.shield;
        if (shield < 0 && hurt) {
            out.add(Happening.of(d, EventParts.DETAIL, e, Loc.get("ui", "event.absorbed", "who", who, "n", -shield)));
        } else {
            changed(out, d, e, who, "event.temp_health", shield);
        }
        // The shred told of an attack counts what temporary armor took of it.
        float shred = by == null ? 0 : by.minShred - Math.max(0, s.getRawStat(Stats.SHRED) - was.shred);
        float wardingShred = by == null ? 0
                : by.minWardingShred - Math.max(0, s.getRawStat(Stats.WARDING_SHRED) - was.wardingShred);
        changed(out, d, e, who, "event.temp_armor", untold((int) s.getStat(Stats.TEMP_ARMOR) - was.armor, shred));
        changed(out, d, e, who, "event.temp_warding",
                untold((int) s.getStat(Stats.TEMP_WARDING) - was.warding, wardingShred));
    }

    private static int untold(int change, float told) {
        return change >= 0 ? change : Math.min(0, change + Math.max(0, Math.round(told)));
    }

    private void changed(Set<Happening> out, LegacyViewDependencies d, Entity e, String who, String what, int by) {
        if (by != 0) {
            String amount = Loc.get("ui", what, "n", Math.abs(by));
            out.add(Happening.of(d, by > 0 ? EventParts.EFFECT : EventParts.DAMAGE, e,
                    Loc.get("ui", by > 0 ? "event.gained" : "event.lost_effect", "who", who, "what",
                            by > 0 ? amount : because(e, amount))));
        }
    }

    /** Whether it says itself what this change was, on a unit it follows: a death, or an effect there is more than one of. */
    static boolean counts(LegacyViewDependencies d, StateChange.AspectChanged change) {
        Entity e = change.removed ? null : d.entities.entity(change.entityId);
        Status s = e == null || !e.contains(Individual.class) || MapLocation.any(e) == null || e.contains(LastKnown.class)
                ? null : Status.any(e);
        if (s != null && "dead".equals(change.aspectId)) {
            return true;
        }
        AspectInstance effect = s == null ? null : s.getAspectInstance(change.aspectId);
        return effect != null && effect.aspect.showValue && effect.value >= 2f
                && d.gameStrings.shouldShowAspectChange(change, SHOWN, SHOWN_STEP);
    }

    // "Koligan Poisoned 2.": how much of it there now is. One that comes or goes whole is mostly in the log.
    private static void effect(Set<Happening> out, LegacyViewDependencies d, Status s, String who, String id, Float before,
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
                out.add(Happening.of(d, EventParts.EFFECT, s.entity(),
                        Loc.get("ui", "event.effect", "who", who, "what", count.group(1), "n", count.group(2))));
                return;
            }
            name = count.group(1);
        }
        if ((change.isNew || change.removed) && !d.gameStrings.shouldShowAspectChange(change, LOGGED, LOGGED_STEP)) {
            out.add(Happening.of(d, EventParts.EFFECT, s.entity(),
                    Loc.get("ui", more ? "event.gained" : "event.lost_effect", "who", who, "what", name)));
        }
    }

    private static boolean same(Was was, Status s, MapLocation at) {
        if (was.alive != s.isAlive() || was.x != at.x || was.y != at.y || was.injury != s.getRawStat(Stats.INJURY)
                || was.shred != s.getRawStat(Stats.SHRED) || was.wardingShred != s.getRawStat(Stats.WARDING_SHRED)
                || was.effects.size() != s.aspects.size() || was.shield != Units.shield(s)
                || was.armor != (int) s.getStat(Stats.TEMP_ARMOR)
                || was.warding != (int) s.getStat(Stats.TEMP_WARDING)) {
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
        is.shield = Units.shield(s);
        is.armor = (int) s.getStat(Stats.TEMP_ARMOR);
        is.warding = (int) s.getStat(Stats.TEMP_WARDING);
        is.x = at.x;
        is.y = at.y;
        for (AspectInstance effect : s.aspects.values()) {
            is.effects.put(effect.aspect.id, effect.value);
        }
        return is;
    }
}
