package wm.module.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.worldwalkergames.legacy.options.Keymap;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.client.mission.data.LastKnown;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.control.PlayerFacingEventLog;
import com.worldwalkergames.legacy.editor.FlashAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashDungeonAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashValidationError;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.action.ActionOutcomeSummary;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.common.StoryQueue;
import com.worldwalkergames.legacy.game.mission.event.StateChange;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.EffectTrigger;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.player.PlayerModel;

import wm.core.buffers.EventLog;
import wm.core.loc.Loc;
import wm.core.nav.Walk;
import wm.module.Game;
import wm.module.screens.Actors;
import wm.module.screens.BattleScreen;
import wm.module.screens.EventParts;
import wm.module.screens.OverlandScreen;

/**
 * Speaks the game's own log for the player: hits and misses, damage, foes
 * coming into sight, whose turn it is, events on the map, refusals. The lines
 * are the game's, in its language; what was logged before the mod joined is
 * not said again.
 */
public final class Narrator implements PlayerFacingEventLog.IHistoricalLogTarget {
    private static final Map<String, String> EVENTS = new HashMap<String, String>();

    static {
        EVENTS.put("damageDealt", EventParts.DAMAGE);
        EVENTS.put("unitRevealed", EventParts.REVEAL);
        EVENTS.put("aspectChanged", EventParts.EFFECT);
        EVENTS.put("relationship", EventParts.NEWS);
        EVENTS.put("myTurn", EventParts.TURN);
        EVENTS.put("eventAdded", EventParts.NEWS);
        EVENTS.put("timeStopped", EventParts.NEWS);
        EVENTS.put("playerJoined", EventParts.PLAYERS);
        EVENTS.put("playerLeft", EventParts.PLAYERS);
        EVENTS.put("participantConnected", EventParts.PLAYERS);
    }

    private final EventLog events;
    private PlayerFacingEventLog log;
    private boolean catchingUp;

    public Narrator(EventLog events) {
        this.events = events;
    }

    public void tick() {
        LegacyViewDependencies d = Game.root();
        notices(d);
        PlayerFacingEventLog now = d == null || d.context == null ? null : d.context.logs;
        if (now == log) {
            return;
        }
        detach();
        log = now;
        if (log != null) {
            catchingUp = true; // subscribing replays everything logged so far
            log.subscribe(this);
            catchingUp = false;
        }
    }

    // ---- goals: the ones a map opens with, and each as it is given ----

    private Object goalsOf;
    private final Set<EID> goals = new HashSet<EID>();

    /** d: the dependencies of the mission or map on screen, or null. */
    public void goals(LegacyViewDependencies d, GameType type) {
        if (d == null || d.entities == null) {
            return;
        }
        if (d.entities != goalsOf) {
            goalsOf = d.entities;
            goals.clear();
        }
        for (Objective goal : Objective.all(d.entities)) {
            if (goal.type == type && goal.visible && goals.add(goal.id())) {
                events.say(EventParts.GOAL, Loc.get("ui", "event.goal", "goal",
                        Actors.clean(d.gameStrings.objectiveName(d.entities, goal))), false);
            }
        }
    }

    // ---- foes moving: shown by the game a tile at a time, logged nowhere ----

    private static final int AT_REST = 12; // frames in one place with no step of its own to come

    private static final class Stand {
        final EID id;
        final Entity foe;
        final String name;
        final List<String> names;
        final String side;
        Walk walk; // since its last move was said
        int frames;
        boolean lost; // its going was said, or there is nothing to say: it fell

        Stand(LegacyViewDependencies d, Entity foe, MapLocation at) {
            this.id = foe.id;
            this.foe = foe;
            this.name = Units.name(d, foe);
            this.names = Happening.names(d, foe);
            this.side = Units.side(d, foe);
            this.walk = new Walk(at.x, at.y);
        }
    }

    private LegacyViewDependencies standsIn;
    private Object standsOf;
    private final Map<EID, Stand> stands = new java.util.LinkedHashMap<EID, Stand>();

    /**
     * foes: those the mission on screen shows. One that goes out of sight stays
     * among them, marked as last known, until the turn changes; then the game
     * forgets it.
     */
    public void moves(LegacyViewDependencies d, List<Entity> foes) {
        standsIn = d;
        if (d.entities != standsOf) {
            standsOf = d.entities;
            stands.clear();
        }
        Board board = Board.of(d);
        if (board == null) {
            return;
        }
        Set<EID> here = new HashSet<EID>();
        for (Entity foe : foes) {
            here.add(foe.id);
            MapLocation at = MapLocation.any(foe);
            if (at == null) {
                continue;
            }
            Stand s = stands.get(foe.id);
            if (s == null) {
                s = new Stand(d, foe, at); // newly met: its revealing was said, and where it is is on the board
                stands.put(foe.id, s);
            }
            boolean hidden = foe.contains(LastKnown.class);
            s.lost &= hidden;
            if (step(s, board)) {
                // One at a time: whoever went before has come to rest, or its way so far is told.
                for (Stand other : stands.values()) {
                    if (other != s) {
                        moved(other);
                    }
                }
                continue;
            }
            s.frames++;
            if (s.frames >= AT_REST && !s.lost && !toCome(d, s.id)) {
                if (hidden) {
                    lost(s);
                } else {
                    moved(s);
                }
            }
        }
        for (Map.Entry<EID, Stand> e : stands.entrySet()) {
            if (here.contains(e.getKey()) || e.getValue().lost) {
                continue;
            }
            if (d.entities.entity(e.getKey()) == null) {
                lost(e.getValue()); // forgotten before it had come to rest
            } else {
                e.getValue().lost = true; // it fell where it stands, and its death is said
            }
        }
    }

    // Whether it has gone on since the last look; the tile told is one of its own that is in sight.
    private static boolean step(Stand s, Board board) {
        MapLocation at = MapLocation.any(s.foe);
        int[] was = s.walk.last();
        if (at == null || was[0] == at.x && was[1] == at.y) {
            return false;
        }
        Board.Spot shown = board.spot(at);
        s.walk.to(at.x, at.y, board.coords(shown.x, shown.y));
        s.frames = 0;
        return true;
    }

    // Whether the game has a step of its still to show: a walk comes whole, and is shown tile by tile.
    private static boolean toCome(LegacyViewDependencies d, EID id) {
        StoryQueue queue = StoryQueue.any(d.entities);
        for (int i = 0; queue != null && i < queue.topLevel.size(); i++) {
            if (toCome((StoryQueue.ChangeContext) queue.topLevel.getItemAt(i), id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean toCome(StoryQueue.ChangeContext changes, EID id) {
        for (int i = changes.index; i < changes.changes.size; i++) {
            StateChange change = changes.changes.get(i);
            if (change instanceof StateChange.EntityMoved && id.equals(((StateChange.EntityMoved) change).entityId)
                    || change instanceof StoryQueue.ChangeContext && toCome((StoryQueue.ChangeContext) change, id)) {
                return true;
            }
        }
        return false;
    }

    private void moved(Stand s) {
        if (!s.walk.started()) {
            return;
        }
        int[] from = s.walk.first();
        int[] to = s.walk.last();
        String line = EventParts.moved(s.name, Board.way(from[0], from[1], to[0], to[1]), s.walk.turns());
        s.walk = new Walk(to[0], to[1]);
        events.say(EventParts.MOVE, s.side, s.id, s.names, line, false);
    }

    // Before anything else is told: what has been walked so far came first.
    private void movedSoFar() {
        Board board = standsIn == null || standsIn.entities != standsOf || BattleScreen.mission() != standsIn ? null
                : Board.of(standsIn);
        if (board == null) {
            return;
        }
        for (Stand s : stands.values()) {
            if (!s.lost) {
                step(s, board);
                moved(s);
            }
        }
    }

    private void lost(Stand s) {
        s.lost = true;
        moved(s); // where it was last, if that is news
        events.say(EventParts.LOST, null, s.id, s.names, Loc.get("ui", "event.lost", "who", s.name), false);
    }

    // ---- what the game floats over the page: tips, warnings, refusals, achievements ----

    private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());

    private void notices(LegacyViewDependencies d) {
        if (d == null || d.popUpManager == null || d.notificationManager == null) {
            return;
        }
        List<Actor> up = new ArrayList<Actor>();
        for (int i = 0; i < d.notificationManager.displays.size; i++) {
            up.add(d.notificationManager.displays.get(i));
        }
        for (Actor a : d.popUpManager.getStage().getRoot().getChildren().toArray()) {
            if (a instanceof FlashValidationError || a instanceof FlashAchievementUnlocked
                    || a instanceof FlashDungeonAchievementUnlocked) {
                up.add(a);
            }
        }
        seen.retainAll(up);
        for (Actor a : up) {
            List<String> lines = seen.contains(a) ? null : Actors.prose(a);
            if (lines != null && !lines.isEmpty()) {
                seen.add(a); // one still being built has no words yet and is asked again
                lines = new ArrayList<String>(lines);
                offer(a, lines);
                events.say(EventParts.NOTICE, Actors.join(lines), false);
            }
        }
    }

    // What a tip on the map can be answered with, "Investigate": its button is out of the cursor's reach.
    private static void offer(Actor in, List<String> lines) {
        if (in instanceof OptionButton && Game.field(in, OptionButton.class, "action")
                == Keymap.Actions.campaign_notificationAction) {
            String label = Actors.joined(in);
            if (label != null && !label.isEmpty()) {
                lines.add(label);
            }
        } else if (in instanceof com.badlogic.gdx.scenes.scene2d.Group) {
            for (Actor child : ((com.badlogic.gdx.scenes.scene2d.Group) in).getChildren().toArray()) {
                offer(child, lines);
            }
        }
    }

    public void detach() {
        if (log != null) {
            log.unsubscribe(this);
            log = null;
        }
    }

    // An event added that the game opens at once, not one left on the map to be chosen.
    private static boolean opensItself(PlayerFacingEventLog.Entry line) {
        LegacyViewDependencies d = BattleScreen.mission() != null ? BattleScreen.mission() : OverlandScreen.campaign();
        if (!"eventAdded".equals(line.category) || d == null || d.entities == null || line.parameters == null) {
            return false;
        }
        for (PlayerFacingEventLog.Reference reference : line.parameters) {
            Event event = reference.role == Role.target && reference.userData instanceof Action.ActionTarget
                    ? Event.byId(d.entities, ((Action.ActionTarget) reference.userData).entityId) : null;
            if (event != null) {
                return event.blocking;
            }
        }
        return false;
    }

    @Override
    public void take(PlayerFacingEventLog.Entry line) {
        // Connections, saves and file changes go by the debug category or below the game's own display level.
        if (catchingUp || "debug".equals(line.category)) {
            return;
        }
        movedSoFar();
        String text = Actors.clean(line.message);
        if ("chatMessage".equals(line.category)) {
            Object from = line.parameters == null || line.parameters.length == 0 ? null : line.parameters[0].userData;
            events.say(EventParts.CHAT, from instanceof PlayerModel && text != null
                    ? Loc.get("ui", "comic.says", "who", ((PlayerModel) from).name, "text", text) : text, false);
            return;
        }
        for (int i = 0; line.parameters != null && i < line.parameters.length; i++) {
            if ("damageDealt".equals(line.category)
                    && line.parameters[i].userData instanceof StateChange.StatusChange) {
                watch.told((StateChange.StatusChange) line.parameters[i].userData);
            }
        }
        if (text != null && (text.contains("**") || counted(line) || walked(line))) {
            // Something the game has no name for; or told with how much of it there is, by the watch; or heard already.
            text = null;
        }
        if (text != null && nameless(line)) {
            text = null; // "Pyarc used .": the name is floated over him, and told by the watch
        }
        if (text != null && opensItself(line)) {
            events.keep(EventParts.NEWS, text); // its dialog says its title
        } else if (text != null) {
            say(java.util.Collections.singletonList(happening(line, text)));
        }
        results(line);
    }

    // Which event a line of the game's log is, and whose, by what it refers to.
    private Happening happening(PlayerFacingEventLog.Entry line, String text) {
        LegacyViewDependencies d = BattleScreen.mission();
        String event = EVENTS.get(line.category);
        EID of = null;
        for (int i = 0; line.parameters != null && i < line.parameters.length; i++) {
            Object about = line.parameters[i].userData;
            Role role = line.parameters[i].role;
            if (about instanceof StateChange.StatusChange) {
                of = ((StateChange.StatusChange) about).entityId;
            } else if (about instanceof StateChange.AspectChanged) {
                of = ((StateChange.AspectChanged) about).entityId;
                event = "dead".equals(((StateChange.AspectChanged) about).aspectId) ? EventParts.DEATH : EventParts.EFFECT;
            } else if (about instanceof EID && of == null) {
                of = (EID) about;
                event = event != null ? event : role == Role.defender ? EventParts.DEFENSE : EventParts.ABILITY;
            }
        }
        if (event == null && "abilityUse".equals(line.category)) {
            event = EventParts.DAMAGE; // the one line of an action that refers to nothing
            of = hurt(d, text);
        }
        return Happening.of(d, event != null ? event : EventParts.NOTICE,
                d == null || of == null ? null : d.entities.entity(of), text);
    }

    // Whose "Koligan takes 3 damage." it is: whoever the game would say it of.
    private EID hurt(LegacyViewDependencies d, String text) {
        for (ActionOutcomeSummary.EntityPrediction p : d == null || used == null
                ? new ArrayList<ActionOutcomeSummary.EntityPrediction>() : used.entitySummaries.values()) {
            if (p.minDamage > 0 && text.equals(Actors.clean(d.gameStrings.presentation(d.entities,
                    com.worldwalkergames.legacy.game.action.RoleMap.with(Role.target, p.entityId),
                    "console.entityTakesDamageSimple", Integer.toString((int) p.minDamage))))) {
                return p.entityId;
            }
        }
        return null;
    }

    private static boolean nameless(PlayerFacingEventLog.Entry line) {
        LegacyViewDependencies d = BattleScreen.mission();
        for (int i = 0; d != null && line.parameters != null && i < line.parameters.length; i++) {
            Object about = line.parameters[i].userData;
            if (about instanceof ActionOutcomeSummary && UnitWatch.name(d, (ActionOutcomeSummary) about) == null) {
                return true;
            }
        }
        return false;
    }

    // "Koligan gained Poisoned.", where "Koligan Poisoned 3." is said for the same.
    private static boolean counted(PlayerFacingEventLog.Entry line) {
        LegacyViewDependencies d = BattleScreen.mission();
        for (int i = 0; d != null && line.parameters != null && i < line.parameters.length; i++) {
            if (line.parameters[i].userData instanceof StateChange.AspectChanged) {
                return UnitWatch.counts(d, (StateChange.AspectChanged) line.parameters[i].userData);
            }
        }
        return false;
    }

    // "Rager used Move.", which the game logs of a walk that broke something: its way was told, and what broke is.
    // A dash is an ability of its own.
    static boolean walked(PlayerFacingEventLog.Entry line) {
        LegacyViewDependencies d = BattleScreen.mission();
        for (int i = 0; d != null && line.parameters != null && i < line.parameters.length; i++) {
            Object about = line.parameters[i].userData;
            Effect effect = !(about instanceof ActionOutcomeSummary) ? null
                    : d.dataContext.getAspectIndex().effect(((ActionOutcomeSummary) about).effectId);
            if (effect != null && effect.verb == Effect.Verb.MOVE && !"heroicDash".equals(effect.id)) {
                return true;
            }
        }
        return false;
    }

    // ---- what an ability did that the log leaves out ----

    private final UnitWatch watch = new UnitWatch();

    /** d: the mission on screen. */
    public void units(LegacyViewDependencies d) {
        if (d != null && d.entities != null) {
            floats(d);
            say(watch.tick(d));
        }
    }

    // ---- what is only floated over the ones fighting ----

    // Among the numbers of an attack, those the log leaves out. What a shield absorbs the watch tells.
    private static final String[] FLOATED = {"pierce", "pierceWarding", "blocked", "wardedBlocked"};
    private static final Set<String> NUMBERS = new HashSet<String>(java.util.Arrays.asList(
            "ui.damageText", "ui.blockedDamageText"));
    // Told by the log or the watch: conditions, who used what, and the names of effects.
    private static final Set<String> TOLD = new HashSet<String>(java.util.Arrays.asList(
            "ui.aspectChangedText", "ui.aspectChangedTextLess", "ui.aspectRemovedText", "ui.aspectConsumedText",
            "ui.countdownText", UnitWatch.ABILITY, UnitWatch.CAUSE));
    // Who has just been seen to take cover: the log says it of no one, and what is behind may stand undamaged.
    private final Set<EID> covered = new HashSet<EID>();
    private final Set<Object> floated = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    private List<java.util.regex.Pattern> patterns;
    private String patternsIn; // the language they were made in

    /**
     * Any other text over a unit is of something special that changed what
     * happened, "Death Prevented!", "Invulnerable", "Curse (-3)": the game's
     * data and mods add their own, so it is known by the script that draws it.
     */
    private boolean special(com.worldwalkergames.legacy.mission.FloatingText text, String said) {
        boolean special = false;
        for (String script : UnitWatch.scripts(text)) {
            if (TOLD.contains(script)) {
                return false;
            }
            special |= !NUMBERS.contains(script);
        }
        for (int i = 0; !special && i < patterns.size(); i++) {
            special = patterns.get(i).matcher(said).matches();
        }
        return special;
    }

    private void floats(LegacyViewDependencies d) {
        String language = d.gameStrings.ui("floatingText.pierce", "9") + d.gameStrings.ui("floatingText.blocked", "9");
        if (!language.equals(patternsIn)) {
            patternsIn = language;
            patterns = new ArrayList<java.util.regex.Pattern>();
            for (String key : FLOATED) {
                String text = Actors.clean(d.gameStrings.ui("floatingText." + key, "987"));
                patterns.add(java.util.regex.Pattern.compile("\\Q" + text.replace("987", "\\E-?\\d+\\Q") + "\\E"));
            }
        }
        Set<Object> up = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        List<Happening> out = new ArrayList<Happening>();
        for (com.worldwalkergames.legacy.mission.FloatingText text
                : d.entities.components(com.worldwalkergames.legacy.mission.FloatingText.class)) {
            up.add(text);
            Entity over = text.associatedPuppet == null || text.params == null || !floated.add(text) ? null
                    : d.entities.entity(text.associatedPuppet);
            String said = over == null || !over.contains(Individual.class) ? null : Actors.clean(text.params.text);
            if (said != null && said.equals(Actors.clean(d.gameStrings.dynamic("script.tookCover")))) {
                covered.add(over.id);
            }
            if (said != null && !said.isEmpty() && special(text, said)) {
                String bare = said.startsWith("(") && said.endsWith(")") ? said.substring(1, said.length() - 1) : said;
                out.add(Happening.of(d, EventParts.DETAIL, over, Loc.get("ui", "event.detail", "who",
                        Actors.clean(d.gameStrings.shortName(d.entities, over)), "what", bare)));
            }
        }
        floated.retainAll(up);
        say(out);
    }

    private void say(List<Happening> lines) {
        if (!lines.isEmpty()) {
            movedSoFar();
        }
        for (Happening line : lines) {
            events.say(line.event, line.side, line.who, line.names, line.text, false);
        }
    }

    private ActionOutcomeSummary used; // its lines are coming in, the last marked as such

    private void results(PlayerFacingEventLog.Entry line) {
        if (!"abilityUse".equals(line.category)) {
            used = null;
            return;
        }
        for (int i = 0; line.parameters != null && i < line.parameters.length; i++) {
            if (line.parameters[i].userData instanceof ActionOutcomeSummary) {
                used = (ActionOutcomeSummary) line.parameters[i].userData;
                LegacyViewDependencies in = BattleScreen.mission();
                if (in != null) {
                    watch.logged(in, used); // "Rager used Gore." is the log's to say
                }
            }
        }
        LegacyViewDependencies d = BattleScreen.mission();
        if (used == null || !line.endLine || d == null) {
            return;
        }
        say(results(d, used, covered));
        covered.clear();
        say(watch.compare(d, used));
        used = null;
    }

    /**
     * The game logs damage done, dodges and blocks. An attack that armor
     * stopped, that cover took, or that wore armor down it only floats over
     * the one attacked: "Koligan took 1 shred."
     */
    static List<Happening> results(LegacyViewDependencies d, ActionOutcomeSummary used, Set<EID> covered) {
        List<Happening> out = new ArrayList<Happening>();
        Effect effect = d.dataContext.getAspectIndex().effect(used.effectId);
        boolean attack = effect != null && effect.verb == Effect.Verb.ATTACK;
        boolean coverHit = false;
        for (ActionOutcomeSummary.EntityPrediction p : used.entitySummaries.values()) {
            Entity e = d.entities.entity(p.entityId);
            coverHit |= e != null && e.contains(StaticScenery.class) && (p.minDamage > 0 || p.minShred > 0);
        }
        for (ActionOutcomeSummary.EntityPrediction p : used.entitySummaries.values()) {
            Entity e = d.entities.entity(p.entityId);
            String who = e == null ? null : Actors.clean(d.gameStrings.shortName(d.entities, e));
            if (who == null) {
                continue;
            }
            List<String> took = new ArrayList<String>();
            boolean unhurt = attack && p.minDamage <= 0 && e.contains(Individual.class) && attacked(used, p)
                    && !defended(d, p);
            if (unhurt && p.minShred <= 0 && p.minWardingShred <= 0 && (coverHit || covered.contains(e.id))) {
                out.add(Happening.of(d, EventParts.DEFENSE, e, Loc.get("ui", "event.cover", "who", who)));
                continue;
            }
            if (p.minShred > 0) {
                took.add(Loc.get("ui", "event.shred", "n", Math.round(p.minShred)));
            }
            if (p.minWardingShred > 0) {
                took.add(Loc.get("ui", "event.warding_shred", "n", Math.round(p.minWardingShred)));
            }
            if (took.isEmpty() && unhurt && !changed(d, p)) {
                took.add(Loc.get("ui", "event.no_damage")); // else the attack would seem to have done nothing at all
            }
            if (!took.isEmpty()) {
                out.add(Happening.of(d, p.minShred > 0 || p.minWardingShred > 0 ? EventParts.DAMAGE : EventParts.DEFENSE,
                        e, Loc.get("ui", "event.took", "who", who, "what", Actors.join(took))));
            }
        }
        return out;
    }

    // The mark of the side it came from is new only once a turn; the one aimed at is in the roles.
    private static boolean attacked(ActionOutcomeSummary used, ActionOutcomeSummary.EntityPrediction p) {
        for (Object aspect : p.aspectsAdded.keys().toArray()) {
            if (String.valueOf(aspect).startsWith("flanking_attackedThisTurn")) {
                return true;
            }
        }
        return used.roles != null && !p.entityId.equals(used.roles.getFirstEntity(Role.self))
                && (p.entityId.equals(used.roles.getFirstEntity(Role.focus))
                        || p.entityId.equals(used.roles.getFirstEntity(Role.target)));
    }

    // "Helly gained Stormthroat Bird.": it did something, and the log says what.
    private static boolean changed(LegacyViewDependencies d, ActionOutcomeSummary.EntityPrediction p) {
        for (Object aspect : p.aspectsAdded.keys().toArray()) {
            StateChange.AspectChanged change = StateChange.AspectChanged.newAspect(p.entityId, String.valueOf(aspect), 1f);
            if (d.dataContext.getAspectIndex().hasAspectAllowValue(change.aspectId)
                    && d.gameStrings.shouldShowAspectChange(change, 1.5f, 2f)) {
                return true;
            }
        }
        return false;
    }

    // "Bogmoor blocked." is in the log.
    private static boolean defended(LegacyViewDependencies d, ActionOutcomeSummary.EntityPrediction p) {
        for (int i = 0; i < p.breakdowns.size; i++) {
            ActionOutcomeSummary.Breakdowns b = p.breakdowns.get(i);
            Effect how = b.type != ActionOutcomeSummary.BreakdownType.ability || b.successfulRuns <= 0 ? null
                    : d.dataContext.getAspectIndex().effect(b.abilityId);
            if (how != null && how.type == EffectTrigger.DEFENSE) {
                return true;
            }
        }
        return false;
    }
}
