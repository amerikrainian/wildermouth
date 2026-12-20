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
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.control.PlayerFacingEventLog;
import com.worldwalkergames.legacy.editor.FlashAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashDungeonAchievementUnlocked;
import com.worldwalkergames.legacy.editor.FlashValidationError;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.model.GameType;

import wm.core.buffers.EventLog;
import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.screens.Actors;
import wm.module.screens.EventParts;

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
        int saidX;
        int saidY;
        int x;
        int y;
        int frames;
    }

    private Object standsOf;
    private final Map<EID, Stand> stands = new HashMap<EID, Stand>();

    /** foes: those in sight in the mission on screen. */
    public void moves(LegacyViewDependencies d, List<Entity> foes) {
        if (d.entities != standsOf) {
            standsOf = d.entities;
            stands.clear();
        }
        Board board = Board.of(d);
        for (Entity foe : foes) {
            MapLocation at = MapLocation.any(foe);
            if (at == null || board == null) {
                continue;
            }
            Stand s = stands.get(foe.id);
            if (s == null) {
                s = new Stand(); // newly met: its revealing was said, and where it is is on the board
                s.saidX = at.x;
                s.saidY = at.y;
                stands.put(foe.id, s);
            }
            if (s.x != at.x || s.y != at.y) {
                s.x = at.x;
                s.y = at.y;
                s.frames = 0;
            } else if (++s.frames == AT_REST && (s.saidX != at.x || s.saidY != at.y)) {
                s.saidX = at.x;
                s.saidY = at.y;
                events.say(EventParts.COMBAT, Loc.get("ui", "event.moved", "who", Units.name(d, foe), "where",
                        board.coords(at.x, at.y)), false);
            }
        }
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

    @Override
    public void take(PlayerFacingEventLog.Entry line) {
        // Connections, saves and file changes go by the debug category or below the game's own display level.
        if (catchingUp || "debug".equals(line.category)) {
            return;
        }
        String text = Actors.clean(line.message);
        if (text != null) {
            String event = EVENTS.get(line.category);
            events.say(event != null ? event : "error".equals(line.category) ? EventParts.NOTICE : EventParts.COMBAT,
                    text, false);
        }
    }
}
