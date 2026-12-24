package wm.module.screens;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import wm.core.settings.Announcements;
import wm.core.settings.BoolSetting;
import wm.core.settings.CategorySetting;
import wm.core.settings.ChoiceSetting;
import wm.core.settings.Setting;
import wm.module.settings.ModSettings;

/**
 * The events the mod speaks; the settings say which are spoken, which are
 * kept in the log, and of those that befall someone, whose are heard.
 */
public final class EventParts {
    private EventParts() {
    }

    /** A unit that comes to rest elsewhere. */
    public static final String MOVE = "move";
    /** Who used what. */
    public static final String ABILITY = "ability";
    /** What stopped an attack: a dodge, a block, cover, armor. */
    public static final String DEFENSE = "defense";
    /** What the game floats over the ones fighting: a stunt, how much was blocked, armor ignored. */
    public static final String DETAIL = "detail";
    /** Health, armor and warding lost. */
    public static final String DAMAGE = "damage";
    public static final String HEALING = "healing";
    /** What helps or hinders a unit, gained, grown, worn down or lost. */
    public static final String EFFECT = "effect";
    public static final String DEATH = "death";
    /** A foe who comes into sight, and one who goes out of it. */
    public static final String REVEAL = "reveal";
    public static final String LOST = "lost";
    /** Turns changing hands. */
    public static final String TURN = "turn";
    public static final String GOAL = "goal";
    /** What happens on the map as time passes. */
    public static final String NEWS = "news";
    /** The game's own notices: tips, warnings, refusals. */
    public static final String NOTICE = "notice";
    /** The others at the table: who comes, goes, is ready, does what. */
    public static final String PLAYERS = "players";
    public static final String CHAT = "chat";
    /** The story as it is told: comics, dialogue. */
    public static final String STORY = "story";
    /** A newer version of the mod is out. */
    public static final String UPDATE = "update";

    /** Whose an event is. */
    public static final String YOURS = "yours";
    public static final String ALLIES = "allies";
    public static final String ENEMIES = "enemies";

    public static void declare(Announcements a) {
        List<String> none = Collections.<String>emptyList();
        List<String> all = Arrays.asList(YOURS, ALLIES, ENEMIES);
        CategorySetting move = a.event(MOVE, none, all);
        move.add(new ChoiceSetting("path", Setting.loc("settings.path"), Arrays.asList(
                new ChoiceSetting.Option(TURNS, Setting.loc("wording.turns")),
                new ChoiceSetting.Option(LAST, Setting.loc("wording.last")),
                new ChoiceSetting.Option(NONE, Setting.loc("wording.none"))), TURNS));
        move.add(new BoolSetting("way", Setting.loc("settings.say_way"), false));
        for (String someones : new String[] {ABILITY, DEFENSE, DETAIL, DAMAGE, HEALING, EFFECT, DEATH, REVEAL}) {
            a.event(someones, none, all);
        }
        a.event(LOST, none, none);
        for (String whole : new String[] {TURN, GOAL, NEWS, NOTICE, PLAYERS, CHAT, STORY, UPDATE}) {
            a.event(whole, none);
        }
    }

    private static final String TURNS = "turns";
    private static final String LAST = "last";
    private static final String NONE = "none";

    /**
     * "Rager moves to 14 10, 17 10": the tiles it turned on and the one it
     * came to, that one alone, or none, and "3 east, 4 north" from where it
     * set out, as the player wants. way: null where it is back there.
     */
    public static String moved(String who, String way, List<String> turns) {
        CategorySetting page = ModSettings.get().announcements.page(Announcements.EVENTS + "." + MOVE);
        String path = ((ChoiceSetting) page.child("path")).get();
        boolean sayWay = ((BoolSetting) page.child("way")).get() && way != null && !way.isEmpty();
        boolean sayWhere = !NONE.equals(path);
        String where = LAST.equals(path) ? turns.get(turns.size() - 1) : String.join(", ", turns);
        return wm.core.loc.Loc.get("ui", sayWay ? sayWhere ? "event.moved" : "event.moved_way"
                : sayWhere ? "event.moved_to" : "event.moved_only", "who", who, "way", way, "where", where);
    }
}
