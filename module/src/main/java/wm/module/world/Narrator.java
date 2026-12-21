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
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.client.mission.data.LastKnown;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.control.PlayerFacingEventLog;
import com.worldwalkergames.legacy.editor.FlashAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashDungeonAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashValidationError;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.effect.Role;

import wm.core.buffers.EventLog;
import wm.core.loc.Loc;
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
        EVENTS.put("damageDealt", EventParts.COMBAT);
        EVENTS.put("unitRevealed", EventParts.COMBAT);
        EVENTS.put("myTurn", EventParts.TURN);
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
                events.say(EventParts.NOTICE, Loc.get("ui", "event.goal", "goal",
                        Actors.clean(d.gameStrings.objectiveName(d.entities, goal))), false);
            }
        }
    }

    // ---- foes moving: shown by the game, logged nowhere ----

    private static final int AT_REST = 12; // frames in one place: a walk passes each tile faster

    private static final class Stand {
        Board.Spot shown; // the tile to say: one of its own that is in sight
        int saidX;
        int saidY;
        int x;
        int y;
        int frames;
        String name;
        boolean lost; // its going was said, or there is nothing to say: it fell
    }

    private Object standsOf;
    private final Map<EID, Stand> stands = new HashMap<EID, Stand>();

    /**
     * foes: those the mission on screen shows. One that goes out of sight stays
     * among them, marked as last known, until the turn changes; then the game
     * forgets it.
     */
    public void moves(LegacyViewDependencies d, List<Entity> foes) {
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
                s = new Stand(); // newly met: its revealing was said, and where it is is on the board
                s.saidX = at.x;
                s.saidY = at.y;
                s.name = Units.name(d, foe);
                stands.put(foe.id, s);
            }
            boolean hidden = foe.contains(LastKnown.class);
            s.lost &= hidden;
            if (!hidden || s.shown == null) {
                s.shown = board.spot(at);
            }
            if (s.x != at.x || s.y != at.y) {
                s.x = at.x;
                s.y = at.y;
                s.frames = 0;
                continue;
            }
            s.frames++;
            if (hidden && !s.lost && s.frames >= AT_REST) {
                lost(s, board);
            } else if (!hidden && s.frames == AT_REST) {
                moved(s, board);
            }
        }
        for (Map.Entry<EID, Stand> e : stands.entrySet()) {
            if (here.contains(e.getKey()) || e.getValue().lost) {
                continue;
            }
            if (d.entities.entity(e.getKey()) == null) {
                lost(e.getValue(), board); // forgotten before it had come to rest
            } else {
                e.getValue().lost = true; // it fell where it stands, which the game's log says
            }
        }
    }

    private void moved(Stand s, Board board) {
        if (s.saidX != s.x || s.saidY != s.y) {
            s.saidX = s.x;
            s.saidY = s.y;
            events.say(EventParts.COMBAT, Loc.get("ui", "event.moved", "who", s.name, "where",
                    board.coords(s.shown.x, s.shown.y)), false);
        }
    }

    private void lost(Stand s, Board board) {
        s.lost = true;
        moved(s, board); // where it was last, if that is news
        events.say(EventParts.COMBAT, Loc.get("ui", "event.lost", "who", s.name), false);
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
                events.say(EventParts.NOTICE, Actors.join(lines), false);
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
        String text = Actors.clean(line.message);
        if (text != null && opensItself(line)) {
            events.keep(EventParts.COMBAT, text); // its dialog says its title
        } else if (text != null) {
            String event = EVENTS.get(line.category);
            events.say(event != null ? event : "error".equals(line.category) ? EventParts.NOTICE : EventParts.COMBAT,
                    text, false);
        }
    }
}
