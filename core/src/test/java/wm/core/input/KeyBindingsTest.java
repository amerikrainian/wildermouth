package wm.core.input;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyBindingsTest {
    private static final int J = 38;
    private static final int K = 39;
    private static final int M = 41;
    private static final int COMMA = 55;

    private final InputRegistry registry = new InputRegistry();
    private final InputAction menu = registry.register(
            InputAction.of("menu", "l").bind(KeyChord.of(M).ctrl().shift()).kept());
    private final InputAction foe = registry.register(
            InputAction.of("foe", "l").bind(KeyChord.of(COMMA)).at(Place.MISSION));
    private final InputAction land = registry.register(
            InputAction.of("land", "l").bind(KeyChord.of(K)).at(Place.MAP));
    private String saved = "";

    private KeyBindings load() {
        return new KeyBindings(registry, saved, new Consumer<String>() {
            @Override
            public void accept(String now) {
                saved = now;
            }
        });
    }

    private static String keys(InputAction action) {
        StringBuilder out = new StringBuilder();
        for (KeyChord c : action.chords()) {
            out.append(c.save()).append(' ');
        }
        return out.toString().trim();
    }

    @Test
    void onlyWhatIsChangedIsSavedAndComesBack() {
        KeyBindings keys = load();
        keys.set(foe, null, KeyChord.of(J).ctrl());
        assertEquals("55 ctrl+38", keys(foe));
        assertEquals("foe=55 ctrl+38", saved);
        keys.set(foe, foe.chords().get(0), KeyChord.of(J));
        assertEquals("38 ctrl+38", keys(foe));

        keys.reset(foe);
        assertEquals("55", keys(foe));
        assertEquals("", saved);

        saved = "foe=ctrl+shift+38;gone=12";
        keys = load();
        assertEquals("ctrl+shift+38", keys(foe));
        assertFalse(keys.isDefault(foe));
        keys.set(foe, foe.chords().get(0), KeyChord.of(COMMA)); // the default, given by hand
        assertEquals("gone=12", saved);
    }

    @Test
    void aKeyCanBeTakenAwayButNotTheLastOfOneThatIsKept() {
        KeyBindings keys = load();
        keys.remove(foe, foe.chords().get(0));
        assertEquals("", keys(foe));
        assertEquals("foe=", saved);
        assertFalse(keys.canRemove(menu));
        keys.remove(menu, menu.chords().get(0));
        assertEquals("ctrl+shift+41", keys(menu));

        saved = "menu=";
        load();
        assertEquals("ctrl+shift+41", keys(menu));
    }

    @Test
    void oneKeyHasOneMeaningInOnePlace() {
        KeyBindings keys = load();
        assertSame(menu, keys.holder(foe, KeyChord.of(M).ctrl().shift()));
        assertNull(keys.holder(foe, KeyChord.of(K)));
        assertEquals(Collections.singletonList(land), keys.elsewhere(foe, KeyChord.of(K)));
        assertSame(foe, keys.holder(menu, KeyChord.of(COMMA)));
    }

    @Test
    void thePlayersKeyStandsAgainstANewDefault() {
        saved = "menu=55;land=39 40";
        KeyBindings keys = load();
        assertEquals("55", keys(menu));
        assertEquals("", keys(foe));
        keys.reset(menu); // and is free again
        assertEquals("55", keys(foe));
        assertEquals("39 40", keys(land));
    }

    @Test
    void anActionThatComesLaterHasItsKeysAndLeavesNoneBehind() {
        saved = "list=38";
        KeyBindings keys = load();
        InputAction list = registry.register(InputAction.of("list", "l").at(Place.MISSION));
        keys.track(list, Collections.singletonList(KeyChord.of(K)));
        assertEquals("38", keys(list));
        registry.remove(list);
        keys.forget(list);
        assertEquals("", saved);
        InputAction other = registry.register(InputAction.of("other", "l").at(Place.MISSION));
        keys.track(other, Collections.singletonList(KeyChord.of(COMMA))); // foe has it
        assertEquals("55", keys(foe));
        assertEquals("", keys(other));
    }

    @Test
    void anUnreadableKeyIsPassedOver() {
        saved = "foe=x 38";
        load();
        assertEquals("38", keys(foe));
    }

    @Test
    void whatAppliesGoesBeforeWhatDoesNot() {
        final boolean[] fighting = {true};
        InputRegistry r = new InputRegistry();
        InputAction plain = r.register(InputAction.of("plain", "l").bind(KeyChord.of(J)));
        InputAction skip = r.register(InputAction.of("skip", "l").bind(KeyChord.of(J).shift())
                .when(new BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return fighting[0];
                    }
                }));
        assertSame(skip, r.match(J, -1, true, false, false));
        fighting[0] = false;
        assertSame(plain, r.match(J, -1, true, false, false));
        assertNull(r.matchExactly(J, true, false, false)); // Shift+J is still free to search by
        assertSame(plain, r.matchExactly(J, false, false, false));
        assertTrue(Arrays.asList(plain, skip).equals(r.actions()));
    }

    @Test
    void anIdleKeyThatIsKeptGoesBeforeOneThatIsTheGames() {
        BooleanSupplier never = new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return false;
            }
        };
        InputRegistry r = new InputRegistry();
        r.register(InputAction.of("mark", "l").bind(KeyChord.of(J)).at(Place.ROAD).when(never).yieldsToGame());
        InputAction list = r.register(
                InputAction.of("list", "l").bind(KeyChord.of(J)).at(Place.MISSION).when(never));
        assertSame(list, r.match(J, -1, false, false, false));
    }
}
