package wm.module.screens;

import java.util.List;

import wm.core.input.KeyChord;

/** Something whose keys {@link KeysScreen} can change: an action of the mod's, or one of the game's. */
interface KeyTarget {
    String title();

    List<KeyChord> chords();

    List<KeyChord> defaults();

    /** Give it a key, in place of another or, with null, beside those it has. */
    void set(KeyChord old, KeyChord chord);

    boolean canRemove();

    void remove(KeyChord chord);

    /** Back to its defaults; what became of any that it did not get back, in sentences. */
    List<String> reset();

    /** What has this key already, so that it cannot be given; or null. */
    String taken(KeyChord chord);

    /** What else answers to this key, in sentences. */
    List<String> also(KeyChord chord);
}
