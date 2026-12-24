package wm.core.sound;

import java.util.ArrayList;
import java.util.List;

/**
 * The board's sounds, in the menu's order. A tile plays one of the first
 * group, at most one of the second, the first listed that applies, and at
 * most one of the third.
 */
public enum Cue {
    ENEMY(Group.TILE, "enemy"),
    HERO(Group.TILE, "hero"),
    ALLY(Group.TILE, "ally"),
    FLOOR(Group.TILE, "floor"),
    WALL(Group.TILE, "wall"),
    BARRIER(Group.TILE, "barrier"),
    PIT(Group.TILE, "pit"),
    SCENERY_GOOD(Group.TILE, "scenery-cover-good"),
    SCENERY_SOME(Group.TILE, "scenery-cover-some"),
    SCENERY_NONE(Group.TILE, "scenery-cover-none"),
    DOOR_CLOSED(Group.TILE, "door-closed"),
    DOOR_OPEN(Group.TILE, "door-open"),
    UNEXPLORED(Group.TILE, "unexplored"),
    INCOMING(Group.OVERLAY, "incoming"),
    ENEMY_REACTION(Group.OVERLAY, "enemy-reaction"),
    HARMFUL_GROUND(Group.OVERLAY, "harmful-ground"),
    ESCAPE_ZONE(Group.OVERLAY, "escape-zone"),
    GOAL(Group.OVERLAY, "goal"),
    REWARD(Group.OVERLAY, "reward"),
    USABLE_SPOT(Group.OVERLAY, "usable-spot"),
    INTERFUSED(Group.OVERLAY, "interfused"),
    OWN_TRAP(Group.OVERLAY, "own-trap"),
    HELPFUL_GROUND(Group.OVERLAY, "helpful-ground"),
    TARGET(Group.AIM, "target"),
    REACH_ONE(Group.AIM, "reach-one"),
    REACH_MORE(Group.AIM, "reach-more");

    /** What a sound tells of; its name is its folder's. */
    public enum Group {
        TILE, OVERLAY, AIM
    }

    public final Group group;
    /** Its file's name without the extension, its setting's key and the end of its locale keys. */
    public final String id;

    Cue(Group group, String id) {
        this.group = group;
        this.id = id;
    }

    /** "tile/enemy.wav" */
    public String file() {
        return group.name().toLowerCase(java.util.Locale.ROOT) + "/" + id + ".wav";
    }

    /** What a tile plays of all that is true of it: the first of each group. */
    public static List<Cue> played(Iterable<Cue> all) {
        Cue[] first = new Cue[Group.values().length];
        for (Cue cue : all) {
            int g = cue.group.ordinal();
            if (first[g] == null || cue.ordinal() < first[g].ordinal()) {
                first[g] = cue;
            }
        }
        List<Cue> out = new ArrayList<Cue>();
        for (Cue cue : first) {
            if (cue != null) {
                out.add(cue);
            }
        }
        return out;
    }
}
