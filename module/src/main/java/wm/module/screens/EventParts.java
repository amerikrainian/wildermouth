package wm.module.screens;

import java.util.Collections;

import wm.core.settings.Announcements;

/** The events the mod speaks; the settings say which are spoken and which are kept in the log. */
public final class EventParts {
    private EventParts() {
    }

    /** What happened in a fight. */
    public static final String COMBAT = "combat";
    /** Turns changing hands. */
    public static final String TURN = "turn";
    /** The game's own notices. */
    public static final String NOTICE = "notice";
    /** The story as it is told: comics, dialogue. */
    public static final String STORY = "story";
    /** A newer version of the mod is out. */
    public static final String UPDATE = "update";

    public static void declare(Announcements a) {
        for (String whole : new String[] {COMBAT, TURN, NOTICE, STORY, UPDATE}) {
            a.event(whole, Collections.<String>emptyList());
        }
    }
}
