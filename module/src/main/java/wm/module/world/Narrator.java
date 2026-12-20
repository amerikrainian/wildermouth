package wm.module.world;

import java.util.HashMap;
import java.util.Map;

import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.control.PlayerFacingEventLog;

import wm.core.buffers.EventLog;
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
