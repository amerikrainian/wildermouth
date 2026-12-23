package wm.module;

import java.util.function.IntConsumer;

import com.badlogic.gdx.Gdx;

import wm.core.graph.GraphDir;
import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.input.KeyChord;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.NavAction;
import wm.core.settings.BoolSetting;
import wm.module.screens.BattleScreen;
import wm.module.screens.HelpScreen;
import wm.module.screens.Looks;
import wm.module.screens.ModMenuScreen;
import wm.module.screens.OverlandScreen;
import wm.module.screens.PointsScreen;
import wm.module.screens.RoadScreen;
import wm.module.settings.ModSettings;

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
            final Buffers buffers, final BattleScreen battle, final OverlandScreen overland,
            final RoadScreen road) {
        final java.util.function.BooleanSupplier looking = new java.util.function.BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return road.viewing();
            }
        };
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
        // X alone stops time on the campaign map, and with Shift goes to a border there.
        keys.register(InputAction.of("look", "help.look").bind(KeyChord.of(52, "key.x").ctrl())
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        nav.say(Looks.say(nav));
                    }
                }));
        keys.register(InputAction.of("buffer.next", "help.buffer.next")
                .labelWhere(looking, "help.road.on")
                .bind(KeyChord.of(22, "key.right").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        if (road.viewing()) {
                            road.look(GraphDir.RIGHT);
                        } else {
                            buffers.controls.nextBuffer();
                        }
                    }
                }));
        keys.register(InputAction.of("buffer.prev", "help.buffer.prev")
                .labelWhere(looking, "help.road.back")
                .bind(KeyChord.of(21, "key.left").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        if (road.viewing()) {
                            road.look(GraphDir.LEFT);
                        } else {
                            buffers.controls.previousBuffer();
                        }
                    }
                }));
        keys.register(InputAction.of("buffer.line.next", "help.buffer.line.next")
                .labelWhere(looking, "help.road.branch.prev")
                .bind(KeyChord.of(19, "key.up").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        if (road.viewing()) {
                            road.look(GraphDir.UP);
                        } else {
                            buffers.controls.nextLine();
                        }
                    }
                }));
        keys.register(InputAction.of("buffer.line.prev", "help.buffer.line.prev")
                .labelWhere(looking, "help.road.branch.next")
                .bind(KeyChord.of(20, "key.down").ctrl())
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        if (road.viewing()) {
                            road.look(GraphDir.DOWN);
                        } else {
                            buffers.controls.previousLine();
                        }
                    }
                }));

        String[] points = {"category.next", "category.prev", "next", "prev"};
        String[] pointKeys = {"key.rightbracket", "key.leftbracket", "key.period", "key.comma"};
        int[] pointCodes = {72, 71, 56, 55};
        for (int i = 0; i < points.length; i++) {
            final boolean category = i < 2;
            final int step = i % 2 == 0 ? 1 : -1;
            keys.register(InputAction.of("points." + points[i], "help.points." + points[i])
                    .bind(KeyChord.of(pointCodes[i], pointKeys[i]))
                    .when(new java.util.function.BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return nav.screen() instanceof PointsScreen;
                        }
                    }).yieldsToGame()
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            PointsScreen screen = (PointsScreen) nav.screen();
                            if (category) {
                                screen.category(step);
                            } else {
                                screen.point(step);
                            }
                        }
                    }));
        }

        keys.register(InputAction.of("points.snap", "help.points.snap").bind(KeyChord.of(73, "key.backslash"))
                .when(new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return nav.screen() instanceof PointsScreen && nav.screen() != road;
                    }
                }).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        BoolSetting snap = ModSettings.get().snapToPoints;
                        snap.toggle();
                        nav.say(Loc.get("ui", snap.get() ? "points.snap_on" : "points.snap_off"));
                    }
                }));
        // The game's character sheets have this key too; Shift+/ stays theirs.
        keys.register(InputAction.of("points.go", "help.points.go").bind(KeyChord.of(76, "key.slash"))
                .labelWhere(on(nav, road), "help.road.mark")
                .when(new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return nav.screen() instanceof PointsScreen && !Gdx.input.isKeyPressed(59) && !Gdx.input.isKeyPressed(60);
                    }
                }).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        ((PointsScreen) nav.screen()).goToSeen();
                    }
                }));

        keys.register(InputAction.of("road.marks.clear", "help.road.marks_clear")
                .bind(KeyChord.of(76, "key.slash").ctrl().shift()).when(on(nav, road)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        road.clearMarks();
                    }
                }));
        keys.register(InputAction.of("road.summary", "help.road.summary")
                .bind(KeyChord.of(62, "key.space").ctrl()).when(on(nav, road)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        road.summary();
                    }
                }));

        keys.register(InputAction.of("hero", "help.hero").bind(KeyChord.of(3, "key.home").ctrl())
                .when(on(nav, battle)).elsewhere(NavAction.HOME)
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.goToHero();
                    }
                }));

        final GraphDir[] dirs = {GraphDir.UP, GraphDir.DOWN, GraphDir.LEFT, GraphDir.RIGHT};
        for (int i = 0; i < dirs.length; i++) {
            final GraphDir dir = dirs[i];
            String name = dir.name().toLowerCase(java.util.Locale.ROOT);
            keys.register(InputAction.of("skip." + name, "help.skip." + name)
                    .bind(KeyChord.of(19 + i, "key." + name).shift())
                    .when(new java.util.function.BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return battle.walking();
                        }
                    }).elsewhere(NavAction.valueOf(dir.name()))
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            battle.skip(dir);
                        }
                    }));
        }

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
        // S: the lands around on the map, what stands beside the tile on a mission's board; the game's own S pans.
        keys.register(InputAction.of("map.around", "help.map.around").bind(KeyChord.of(47, "key.s"))
                .when(new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return nav.screen() == overland || battle.walking();
                    }
                }).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        if (nav.screen() == battle) {
                            battle.around();
                        } else {
                            overland.around();
                        }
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
