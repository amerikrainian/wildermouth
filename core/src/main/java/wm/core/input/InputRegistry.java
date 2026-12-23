package wm.core.input;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The mod's own keys, in registration order (which is the key help's order
 * within a group). A key press resolves to the action whose chord matches
 * with the most required modifiers: Alt+Up is the section jump, Up and
 * Shift+Up the plain move. No match = not ours; the press falls through to
 * the game. Two actions may have one chord where they never act in one place.
 */
public final class InputRegistry {
    private final List<InputAction> actions = new ArrayList<InputAction>();

    public InputAction register(InputAction action) {
        for (InputAction existing : actions) {
            if (existing.id.equals(action.id)) {
                throw new IllegalArgumentException("input action registered twice: " + action.id);
            }
            for (KeyChord mine : existing.meets(action) ? action.allChords() : Collections.<KeyChord>emptyList()) {
                for (KeyChord theirs : existing.allChords()) {
                    if (mine.sameChord(theirs)) {
                        throw new IllegalArgumentException(
                                "chord of " + action.id + " is already bound to " + existing.id);
                    }
                }
            }
        }
        actions.add(action);
        return action;
    }

    public void remove(InputAction action) {
        actions.remove(action);
    }

    /** The action with this id, or null. */
    public InputAction find(String id) {
        for (InputAction action : actions) {
            if (action.id.equals(id)) {
                return action;
            }
        }
        return null;
    }

    public List<InputAction> actions() {
        return Collections.unmodifiableList(actions);
    }

    /**
     * digit: the pressed key's digit index (0 for "1"), or -1 for a non-digit key.
     * What applies now goes before what does not, so Shift+Up is Up where it has
     * no meaning of its own; with nothing that applies, the answer is what the key
     * is elsewhere, first what keeps the press from the game.
     */
    public InputAction match(int keycode, int digit, boolean shift, boolean ctrl, boolean alt) {
        InputAction best = null;
        InputAction idle = null;
        int bestScore = -1;
        int idleScore = -1;
        for (InputAction action : actions) {
            for (KeyChord chord : action.allChords()) {
                if (!chord.matches(keycode, digit, shift, ctrl, alt)
                        || action.isExact() && !chord.exactly(shift, ctrl, alt)) {
                    continue;
                }
                int score = chord.specificity();
                if (score > bestScore && action.isAvailable()) {
                    best = action;
                    bestScore = score;
                } else if (score > idleScore
                        || score == idleScore && idle.isYieldingToGame() && !action.isYieldingToGame()) {
                    idle = action;
                    idleScore = score;
                }
            }
        }
        return best != null ? best : idle;
    }

    /** What applies now and has this very chord, no modifier more or less; or null. */
    public InputAction matchExactly(int keycode, boolean shift, boolean ctrl, boolean alt) {
        KeyChord pressed = KeyChord.of(keycode, shift, ctrl, alt);
        for (InputAction action : actions) {
            if (action.has(pressed) && action.isAvailable()) {
                return action;
            }
        }
        return null;
    }
}
