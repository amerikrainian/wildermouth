package wm.module.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectFloatMap;
import com.badlogic.gdx.utils.ObjectMap;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.action.ActionOutcomeSummary;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.mission.TileFeedbackStyle;
import com.worldwalkergames.legacy.game.mission.event.StateChange;
import com.worldwalkergames.legacy.game.mission.model.Door;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.options.InterfaceOptions;

import wm.core.loc.Loc;
import wm.core.nav.Walk;
import wm.core.text.Chances;
import wm.module.Game;
import wm.module.screens.Actors;

/**
 * What the game shows of the action under the cursor before it is taken: its
 * card with the chances, the way a move goes and what it does to the hero,
 * whom it brings within reach. The game works these out over the frame or two
 * after the cursor has come, and marks the tiles; a caller asks only then.
 */
public final class Foresight {
    private Foresight() {
    }

    private static PotentialAction action(LegacyViewDependencies d) {
        UISelectionState selection = UISelectionState.any(d.entities);
        return selection == null ? null : selection.getHighestPriorityAction();
    }

    private static boolean moves(PotentialAction action) {
        return action != null && action.effect.verb == Effect.Verb.MOVE;
    }

    /** The way the move in hand goes, if it ends on this tile; else null. */
    private static int[][] path(PotentialAction action, int x, int y) {
        for (int t = 0; moves(action) && t < action.targets.length; t++) {
            for (Action.ActionTarget choice : action.targets[t].choices) {
                if (choice.path != null && choice.path.length > 1 && choice.path[choice.path.length - 1][0] == x
                        && choice.path[choice.path.length - 1][1] == y) {
                    return choice.path;
                }
            }
        }
        return null;
    }

    /** "13 4, 11 6": the tile each straight stretch of the move here ends on; null where there is none. */
    public static String path(LegacyViewDependencies d, int x, int y) {
        int[][] path = path(action(d), x, y);
        if (path == null) {
            return null;
        }
        Board board = Board.of(d);
        Walk walk = new Walk(path[0][0], path[0][1]);
        for (int i = 1; i < path.length; i++) {
            walk.to(path[i][0], path[i][1], board.coords(path[i][0], path[i][1]));
        }
        return String.join(", ", walk.turns());
    }

    // ---- the game's card ----

    /**
     * What the action would do: "87%, 6 damage, 15% stunt, Rocks: 42%, 4
     * damage", the one aimed at first and unnamed; of a move, what it does to
     * who makes it. Null before the game has worked it out, and where there is
     * nothing to say.
     */
    public static String forecast(LegacyViewDependencies d, int x, int y, Entity aimedAt, boolean chanceOnly) {
        PotentialAction action = action(d);
        ActionOutcomeSummary p = action == null ? null : action.prediction;
        if (p == null || !p.adequate || p.numberOfRuns <= 0) {
            return null;
        }
        if (moves(action)) {
            UISelectionState selection = UISelectionState.any(d.entities);
            ActionOutcomeSummary.EntityPrediction own = path(action, x, y) == null ? null
                    : p.entitySummaries.get(selection.selectedEntity());
            List<String> does = own == null ? new ArrayList<String>() : effects(d, p, own).told(false);
            return does.isEmpty() ? null : Actors.join(does);
        }
        boolean attack = action.effect.verb == Effect.Verb.ATTACK;
        List<String> parts = new ArrayList<String>();
        for (ActionOutcomeSummary.EntityPrediction ep : p.entitySummaries.values()) {
            Entity e = d.entities.entity(ep.entityId);
            Chances chances = e == null ? new Chances() : effects(d, p, ep);
            boolean aimed = e != null && e == aimedAt;
            if (chances.isEmpty()) {
                continue;
            }
            List<String> does = chances.told(attack && aimed);
            if (aimed) {
                if (chanceOnly) {
                    return does.get(0);
                }
                does.addAll(odds(ep));
                parts.add(0, Actors.join(does));
            } else {
                parts.add(Loc.get("ui", "comic.says", "who",
                        Actors.clean(d.gameStrings.shortName(d.entities, e)), "text", Actors.join(does)));
            }
        }
        if (parts.isEmpty() && p.successfulRuns < p.numberOfRuns) {
            return "0%"; // it cannot come off
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private static Chances effects(LegacyViewDependencies d, ActionOutcomeSummary p,
            ActionOutcomeSummary.EntityPrediction ep) {
        Chances out = new Chances();
        amount(out, d, p, 10, "prediction.damage", ep.runsWithAnyDamage, ep.minDamage, ep.maxDamage);
        amount(out, d, p, 5, "prediction.shred", ep.runsWithAnyShred, ep.minShred, ep.maxShred);
        amount(out, d, p, 5, "prediction.wardingShred", ep.runsWithAnyWardingShred, ep.minWardingShred,
                ep.maxWardingShred);
        aspects(out, d, p, ep, ep.aspectsAdded, true);
        aspects(out, d, p, ep, ep.aspectsRemoved, false);
        return out;
    }

    private static void amount(Chances out, LegacyViewDependencies d, ActionOutcomeSummary p, float weight, String key,
            float runs, float min, float max) {
        if (max > 0) {
            out.add(runs / p.numberOfRuns, weight, Actors.clean(min == max ? d.gameStrings.ui(key + "Exact", number(max))
                    : d.gameStrings.ui(key + "Range", number(min), number(max))));
        }
    }

    private static String number(float v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(Math.round(v * 10) / 10f);
    }

    // Those the card shows: weighty enough, and more or less of them than there is now.
    private static void aspects(Chances out, LegacyViewDependencies d, ActionOutcomeSummary p,
            ActionOutcomeSummary.EntityPrediction ep, ObjectFloatMap<String> changed, boolean gained) {
        float least = InterfaceOptions.in(d.entities).predictionCardMinimumAspectPriority;
        Status status = Status.byId(d.entities, ep.entityId);
        for (Object key : changed.keys().toArray()) {
            String id = String.valueOf(key);
            Aspect aspect = d.dataContext.getAspectIndex().aspect(id);
            if (aspect == null || (gained ? aspect.addedImportance : aspect.removedImportance) < least) {
                continue;
            }
            AspectInstance has = status == null ? null : status.getAspectInstance(id);
            float now = has == null ? 0f : has.value;
            float then = ep.aspectValues.get(id, gained ? now + 1 : 0f);
            if (gained ? then <= now : then >= now) {
                continue;
            }
            String name = Actors.clean(d.gameStrings.aspectName(d.entities, id));
            int by = Math.round(Math.abs(then - now));
            if (name == null || name.contains("**")) {
                continue;
            }
            out.add(changed.get(id, 0f) / p.numberOfRuns, 1, Loc.get("ui", gained ? "forecast.gains" : "forecast.loses",
                    "what", aspect.showValue && by > 1 ? Loc.get("ui", "cards.count", "who", name, "n", by) : name));
        }
    }

    // The card's last line and its shield: the chance of a stunt, and how much cover is in the way.
    private static List<String> odds(ActionOutcomeSummary.EntityPrediction ep) {
        float cover = 0;
        float stunt = 0;
        for (ActionOutcomeSummary.Breakdowns b : ep.breakdowns) {
            if (b.min == null || b.type != ActionOutcomeSummary.BreakdownType.abilityDefender
                    && b.type != ActionOutcomeSummary.BreakdownType.stuntRoll) {
                continue;
            }
            for (StateChange.Contribution c : b.min.contributions) {
                if ("totalCover".equals(c.otherSource)) {
                    cover = c.impact;
                } else if (b.type == ActionOutcomeSummary.BreakdownType.stuntRoll
                        && "FINAL_STUNT_CHANCE".equals(c.otherSource)) {
                    stunt = c.impact;
                }
            }
        }
        List<String> out = new ArrayList<String>();
        if (cover > 0) {
            out.add(Loc.get("ui", cover < 15 ? "forecast.cover1" : cover < 30 ? "forecast.cover2"
                    : cover < 45 ? "forecast.cover3" : "forecast.cover4"));
        }
        if (stunt > 0) {
            out.add(Loc.get("ui", "forecast.stunt", "n", Math.round(stunt * 100)));
        }
        return out;
    }

    // ---- the marks on the board ----

    private static Array<UISelectionState.FeedbackEntry> marks(LegacyViewDependencies d, String category) {
        ObjectMap<String, Array<UISelectionState.FeedbackEntry>> all = Game.field(UISelectionState.any(d.entities),
                UISelectionState.class, "feedbackCategories");
        Array<UISelectionState.FeedbackEntry> out = all == null ? null : all.get(category);
        return out == null ? new Array<UISelectionState.FeedbackEntry>() : out;
    }

    private static String id(UISelectionState.FeedbackEntry mark) {
        TileFeedbackStyle style = mark.feedback;
        return style == null ? "" : style.id;
    }

    /** "flanks Gorgon": whom the hero would flank from the end of the move in hand. */
    public static String flanks(LegacyViewDependencies d, int x, int y) {
        List<EID> who = attackable(d, x, y, true);
        return who.isEmpty() ? null : Loc.get("ui", "forecast.flanks", "who", names(d, who));
    }

    /** "reaches Rager": whom they could attack from there without flanking; more than two, or if count, by number. */
    public static String reach(LegacyViewDependencies d, int x, int y, boolean count) {
        List<EID> who = attackable(d, x, y, false);
        return who.isEmpty() ? null : Loc.get("ui", "forecast.reaches", "who",
                count || who.size() > 2 ? String.valueOf(who.size()) : names(d, who));
    }

    private static List<EID> attackable(LegacyViewDependencies d, int x, int y, boolean flanking) {
        if (path(action(d), x, y) == null) {
            return new ArrayList<EID>();
        }
        List<EID> flanked = new ArrayList<EID>();
        List<EID> reached = new ArrayList<EID>();
        for (UISelectionState.FeedbackEntry mark : marks(d, "ability")) {
            if (mark.entityId != null && "ABLE_TO_ATTACK_FLANKING".equals(id(mark)) && !flanked.contains(mark.entityId)) {
                flanked.add(mark.entityId);
            } else if (mark.entityId != null && "ABLE_TO_ATTACK".equals(id(mark)) && !reached.contains(mark.entityId)) {
                reached.add(mark.entityId);
            }
        }
        reached.removeAll(flanked);
        return flanking ? flanked : reached;
    }

    private static String names(LegacyViewDependencies d, List<EID> who) {
        List<String> out = new ArrayList<String>();
        for (EID one : who) {
            out.add(Actors.clean(d.gameStrings.shortName(d.entities, d.entities.entity(one))));
        }
        return Actors.join(out);
    }

    private static final String WITH = "wallingWith|";

    /** "walling with Arthtia, not Tomelia": the partners the move in hand wins the hero and those it costs. */
    public static String walling(LegacyViewDependencies d, int x, int y) {
        PotentialAction action = action(d);
        ActionOutcomeSummary p = path(action, x, y) == null ? null : action.prediction;
        ActionOutcomeSummary.EntityPrediction own = p == null || !p.adequate ? null
                : p.entitySummaries.get(UISelectionState.any(d.entities).selectedEntity());
        if (own == null) {
            return null;
        }
        String won = partners(d, own, true);
        String lost = partners(d, own, false);
        return won != null && lost != null ? Loc.get("ui", "forecast.walling_change", "who", won, "not", lost)
                : won != null ? Loc.get("ui", "forecast.walling", "who", won)
                : lost != null ? Loc.get("ui", "forecast.walling_not", "who", lost) : null;
    }

    // As it stands at the end: one walked past on the way is won and lost again.
    private static String partners(LegacyViewDependencies d, ActionOutcomeSummary.EntityPrediction own, boolean won) {
        List<EID> who = new ArrayList<EID>();
        Status status = Status.byId(d.entities, own.entityId);
        for (Object key : own.aspectValues.keys().toArray()) {
            String id = String.valueOf(key);
            boolean had = status != null && status.hasAspect(id);
            boolean has = own.aspectValues.get(id, 0f) > 0;
            Aspect aspect = id.startsWith(WITH) && had != won && has == won ? d.dataContext.getAspectIndex().aspect(id) : null;
            EID with = aspect == null || aspect.parameters == null || aspect.parameters.size == 0 ? null
                    : aspect.parameters.get(0).id;
            if (with != null && d.entities.entity(with) != null) {
                who.add(with);
            }
        }
        return who.isEmpty() ? null : names(d, who);
    }

    /** Whether the game marks what is on the tile as beyond the hero in hand: a foe to attack, a door to open. */
    public static boolean outOfReach(LegacyViewDependencies d, int x, int y) {
        PotentialAction action = action(d);
        boolean door = action != null && "openDoor".equals(action.effect.id);
        for (UISelectionState.FeedbackEntry mark : marks(d, "inferFail")) {
            if ("OUT_OF_RANGE".equals(id(mark)) && mark.x == x && mark.y == y) {
                return true;
            }
            if (door) {
                Entity on = Board.of(d).subject(x, y);
                return on != null && on.contains(Door.class);
            }
        }
        return false;
    }
}
