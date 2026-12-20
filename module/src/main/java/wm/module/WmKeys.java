package wm.module;

import java.util.function.IntConsumer;

import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.input.KeyChord;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.NavAction;
import wm.module.screens.BattleScreen;
import wm.module.screens.HelpScreen;
import wm.module.screens.ModMenuScreen;
import wm.module.screens.OverlandScreen;

/**
 * The mod's key table: every key of our own, bound here and nowhere else.
 * {@link WmInput} resolves presses through it, the key help reads labels and
 * spoken chords from it, and the dev driver drives it. Registration order is
 * the key help's order within a group: what the focused control answers,
 * then movement.
 *
 * <p>Picking a key: no bare letters (type-ahead owns them in menus), so new
 * keys take Ctrl, Shift or Alt tiers. The campaign map has no type-ahead and
 * steers by letters; all the game does with those there has another key too. Keycodes are the game's libGDX
 * ({@code Input.Keys}).
 */
final class WmKeys {
    private WmKeys() {
    }

    static InputRegistry build(final HelpScreen help, final ModMenuScreen menu, final GraphNavigator nav,
            final Buffers buffers, final BattleScreen battle, final OverlandScreen overland) {
        InputRegistry keys = new InputRegistry();

        keys.register(InputAction.of("menu", "help.menu")
                .bind(KeyChord.of(41, "key.m").ctrl().shift())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        menu.toggle();
                    }
                }));

        keys.register(InputAction.of("help", "help.title")
                .bind(KeyChord.of(131, "key.f1"))
                .overOverlay().unlisted()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        help.toggle();
                    }
                }));

        keys.register(InputAction.nav(NavAction.ACTIVATE, "help.nav.ACTIVATE")
                .bind(KeyChord.of(66, "key.enter")).alias(KeyChord.of(160, "key.enter")));
        keys.register(InputAction.nav(NavAction.SECONDARY, "help.nav.SECONDARY")
                .bind(KeyChord.of(67, "key.backspace")));
        keys.register(InputAction.nav(NavAction.UP, "help.nav.UP").bind(KeyChord.of(19, "key.up")));
        keys.register(InputAction.nav(NavAction.DOWN, "help.nav.DOWN").bind(KeyChord.of(20, "key.down")));
        keys.register(InputAction.nav(NavAction.LEFT, "help.nav.LEFT").bind(KeyChord.of(21, "key.left")));
        keys.register(InputAction.nav(NavAction.RIGHT, "help.nav.RIGHT").bind(KeyChord.of(22, "key.right")));
        keys.register(InputAction.nav(NavAction.NEXT_STOP, "help.nav.NEXT_STOP")
                .bind(KeyChord.of(61, "key.tab")));
        keys.register(InputAction.nav(NavAction.PREV_STOP, "help.nav.PREV_STOP")
                .bind(KeyChord.of(61, "key.tab").shift()));
        keys.register(InputAction.nav(NavAction.HOME, "help.nav.HOME").bind(KeyChord.of(3, "key.home")));
        keys.register(InputAction.nav(NavAction.END, "help.nav.END").bind(KeyChord.of(123, "key.end")));
        keys.register(InputAction.nav(NavAction.REGION_PREV, "help.nav.REGION_PREV")
                .bind(KeyChord.of(19, "key.up").alt()));
        keys.register(InputAction.nav(NavAction.REGION_NEXT, "help.nav.REGION_NEXT")
                .bind(KeyChord.of(20, "key.down").alt()));
        // Escape answers only a live search or a screen's onCancel, and
        // opening the help ends the search: never worth a row.
        keys.register(InputAction.nav(NavAction.CANCEL, "help.nav.CANCEL")
                .bind(KeyChord.of(111, "key.escape")).unlisted());

        // Review: Ctrl+Left/Right switch buffers; Ctrl+Up steps through a
        // buffer, away from the line review lands on, Ctrl+Down back to it.
        // They only read, so they answer over the help overlay too.
        keys.register(InputAction.of("buffer.next", "help.buffer.next")
                .bind(KeyChord.of(22, "key.right").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        buffers.controls.nextBuffer();
                    }
                }));
        keys.register(InputAction.of("buffer.prev", "help.buffer.prev")
                .bind(KeyChord.of(21, "key.left").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        buffers.controls.previousBuffer();
                    }
                }));
        keys.register(InputAction.of("buffer.line.next", "help.buffer.line.next")
                .bind(KeyChord.of(19, "key.up").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        buffers.controls.nextLine();
                    }
                }));
        keys.register(InputAction.of("buffer.line.prev", "help.buffer.line.prev")
                .bind(KeyChord.of(20, "key.down").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        buffers.controls.previousLine();
                    }
                }));

        keys.register(InputAction.of("target.next", "help.target.next")
                .bind(KeyChord.of(56, "key.period"))
                .when(on(nav, battle))
                .yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.cycle(1);
                    }
                }));
        keys.register(InputAction.of("target.prev", "help.target.prev")
                .bind(KeyChord.of(55, "key.comma"))
                .when(on(nav, battle))
                .yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.cycle(-1);
                    }
                }));

        // The screen offers the key help those that lead somewhere, by name (OverlandScreen.keys).
        for (int i = 0; i < OverlandScreen.KEYS.length; i++) {
            final int eighth = i;
            String letter = OverlandScreen.KEYS[i];
            KeyChord chord = KeyChord.of(29 + letter.charAt(0) - 'a', "key." + letter);
            keys.register(InputAction.of("map." + letter, "screen.overland").bind(chord)
                    .when(on(nav, overland)).yieldsToGame().unlisted()
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            overland.step(eighth, false);
                        }
                    }));
            keys.register(InputAction.of("map.border." + letter, "screen.overland").bind(chord.shift())
                    .when(on(nav, overland)).yieldsToGame().unlisted()
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            overland.step(eighth, true);
                        }
                    }));
        }
        keys.register(InputAction.of("map.around", "help.map.around").bind(KeyChord.of(47, "key.s"))
                .when(on(nav, overland)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        overland.around();
                    }
                }));
        return keys;
    }

    private static java.util.function.BooleanSupplier on(final GraphNavigator nav, final AccessScreen screen) {
        return new java.util.function.BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return nav.screen() == screen;
            }
        };
    }
}
