package wm.core.nav;

import java.util.Collections;
import java.util.List;

import wm.core.graph.GraphBuilder;

/**
 * One accessibility screen: a poll-activated, immediate-mode graph
 * declaration. {@link #isActive()} is polled every frame against live game
 * state; {@link #build} is called on every render and must declare controls
 * fresh from live game state each call (no retained tree, no rebuild
 * bookkeeping) — focus persists by ControlId identity.
 */
public abstract class AccessScreen {
    /** Stable identity for stack diffing and logs. */
    public abstract String key();

    /** Polled every frame. Exceptions are treated as inactive (and logged). */
    public abstract boolean isActive();

    /** Declare the screen's graph. Immediate mode: fresh per render. */
    public abstract void build(GraphBuilder b);

    /**
     * What the screen is reading right now, when one screen reads a series of
     * things (a decision phase followed by another). Compared by identity
     * every frame: a different one is a new screen to the player, so the
     * screen reopens (its name spoken, focus landing fresh). Null = one
     * occasion for as long as the screen is active.
     */
    public Object occasion() {
        return null;
    }

    /** Spoken when the screen gains the navigator. Null = silent. */
    public String screenName() {
        return null;
    }

    /** Stack order among simultaneously-active screens; highest wins. */
    public int layer() {
        return 0;
    }

    public boolean allowsTypeahead() {
        return true;
    }

    /** The stop initial focus should land in, or null for the start node. */
    public Object initialFocusStop() {
        return null;
    }

    /**
     * The keys that act here right now beyond the navigator's own (the game's
     * hotkeys for the current state), read fresh from live game state each
     * call. The key help lists them first.
     */
    public List<KeyOffer> keys() {
        return Collections.emptyList();
    }

    /**
     * Escape with no search to cancel. True = the screen took it; false lets
     * it fall through to the game.
     */
    public boolean onCancel() {
        return false;
    }

    /**
     * Whether this screen now reads the very thing another was reading (its
     * occasion): a popup another slipped in beneath, one place up the stack.
     * The player is where they were, so nothing is said and focus stays.
     */
    public boolean takesOver(AccessScreen from, Object occasion) {
        return false;
    }

    /**
     * Whether an arrow with nowhere to go stays here, doing nothing, instead
     * of reaching the game: a popup's own keys would move on to its next page.
     */
    public boolean keepsArrows() {
        return false;
    }

    /**
     * Whether this is what lies beneath everything else (a battle, the map),
     * which waits while what was over it has more to come. A popup or a story
     * coming back is read at once.
     */
    public boolean waitsBeneath() {
        return false;
    }

    /**
     * Asked once the screen has gone: whether the game is still working on
     * what comes next. While it is, what lay beneath is not announced, as it
     * may be covered again at once (a story's choice, then its outcome).
     */
    public boolean moreToCome() {
        return false;
    }

    /**
     * While attached, keys the navigator leaves unconsumed stay with the mod
     * instead of falling through to the game (an overlay of the mod's own,
     * with the game's screen still live underneath).
     */
    public boolean exclusive() {
        return false;
    }
}
