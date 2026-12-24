package wm.module;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

import wm.core.graph.GraphDir;
import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.input.KeyChord;
import wm.core.input.Place;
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
import wm.module.world.Lands;

/**
 * The mod's key table: every key of our own, bound here and nowhere else.
 * {@link WmInput} resolves presses through it, the key help reads labels and
 * spoken chords from it, and the dev driver drives it. Registration order is
 * the key help's order within a group: what the focused control answers,
 * then movement. These are the defaults: the player may give any of them
 * another key ({@link wm.core.input.KeyBindings}).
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
        final String general = "keys.general";
        final String moving = "keys.moving";
        final String review = "keys.review";
        final String points = "keys.points";
        final String mission = "keys.mission";
        final String map = "keys.map";
        final String omenroad = "keys.road";

        keys.register(InputAction.of("menu", "help.menu")
                .bind(KeyChord.of(41).ctrl().shift()).group(general).kept()
                .overOverlay()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        menu.toggle();
                    }
                }));

        keys.register(InputAction.of("configure", "help.configure")
                .bind(KeyChord.of(43).ctrl().shift()).group(general)
                .when(new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return nav.focusedNode() != null;
                    }
                })
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        menu.configure(nav.focusedNode());
                    }
                }));

        keys.register(InputAction.of("help", "help.title")
                .bind(KeyChord.of(131)).exact().group(general)
                .overOverlay().unlisted()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        help.toggle();
                    }
                }));

        keys.register(InputAction.nav(NavAction.ACTIVATE, "help.nav.ACTIVATE")
                .bind(KeyChord.of(66)).alias(KeyChord.of(160)).exact() // Alt+Enter is the game's
                .group(moving).kept());
        keys.register(InputAction.nav(NavAction.SECONDARY, "help.nav.SECONDARY")
                .bind(KeyChord.of(67))
                .group(moving).kept());
        keys.register(InputAction.nav(NavAction.UP, "help.nav.UP").bind(KeyChord.of(19))
                .group(moving).kept());
        keys.register(InputAction.nav(NavAction.DOWN, "help.nav.DOWN").bind(KeyChord.of(20))
                .group(moving).kept());
        keys.register(InputAction.nav(NavAction.LEFT, "help.nav.LEFT").bind(KeyChord.of(21))
                .group(moving));
        keys.register(InputAction.nav(NavAction.RIGHT, "help.nav.RIGHT").bind(KeyChord.of(22))
                .group(moving));
        keys.register(InputAction.nav(NavAction.NEXT_STOP, "help.nav.NEXT_STOP")
                .bind(KeyChord.of(61)).exact() // and Ctrl+Tab
                .group(moving));
        keys.register(InputAction.nav(NavAction.PREV_STOP, "help.nav.PREV_STOP")
                .bind(KeyChord.of(61).shift()).exact()
                .group(moving));
        keys.register(InputAction.nav(NavAction.HOME, "help.nav.HOME").bind(KeyChord.of(3))
                .group(moving));
        keys.register(InputAction.nav(NavAction.END, "help.nav.END").bind(KeyChord.of(123))
                .group(moving));
        keys.register(InputAction.nav(NavAction.REGION_PREV, "help.nav.REGION_PREV")
                .bind(KeyChord.of(19).alt())
                .group(moving));
        keys.register(InputAction.nav(NavAction.REGION_NEXT, "help.nav.REGION_NEXT")
                .bind(KeyChord.of(20).alt())
                .group(moving));
        // Escape answers only a live search or a screen's onCancel, and
        // opening the help ends the search: never worth a row.
        keys.register(InputAction.nav(NavAction.CANCEL, "help.nav.CANCEL")
                .bind(KeyChord.of(111)).unlisted().fixed());

        // Review: Ctrl+Left/Right switch buffers; Ctrl+Up steps through a
        // buffer, away from the line review lands on, Ctrl+Down back to it.
        // They only read, so they answer over the help overlay too.
        // X alone stops time on the campaign map, and with Shift goes to a border there.
        keys.register(InputAction.of("look", "help.look").group(review).bind(KeyChord.of(52).ctrl())
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        nav.say(Looks.say(nav));
                    }
                }));
        keys.register(InputAction.of("buffer.next", "help.buffer.next").group(review)
                .labelWhere(looking, "help.road.on")
                .bind(KeyChord.of(22).ctrl())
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
        keys.register(InputAction.of("buffer.prev", "help.buffer.prev").group(review)
                .labelWhere(looking, "help.road.back")
                .bind(KeyChord.of(21).ctrl())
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
        keys.register(InputAction.of("buffer.line.next", "help.buffer.line.next").group(review)
                .labelWhere(looking, "help.road.branch.prev")
                .bind(KeyChord.of(19).ctrl())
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
        keys.register(InputAction.of("buffer.line.prev", "help.buffer.line.prev").group(review)
                .labelWhere(looking, "help.road.branch.next")
                .bind(KeyChord.of(20).ctrl())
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

        String[] pointIds = {"category.next", "category.prev", "next", "prev"};
        KeyChord[] pointKeys = {KeyChord.of(72).ctrl(), KeyChord.of(71).ctrl(), KeyChord.of(72), KeyChord.of(71)};
        for (int i = 0; i < pointIds.length; i++) {
            final boolean category = i < 2;
            final int step = i % 2 == 0 ? 1 : -1;
            keys.register(InputAction.of("points." + pointIds[i], "help.points." + pointIds[i])
                    .group(points).at(Place.MISSION, Place.MAP, Place.ROAD)
                    .bind(pointKeys[i]).exact()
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

        for (final int step : new int[] {1, -1}) {
            String id = step > 0 ? "points.kind.next" : "points.kind.prev";
            keys.register(InputAction.of(id, "help." + id).group(points).at(Place.MISSION, Place.MAP)
                    .bind(KeyChord.of(step > 0 ? 72 : 71).shift()).exact()
                    .when(new java.util.function.BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return nav.screen() instanceof PointsScreen && ((PointsScreen) nav.screen()).scanner() != null
                                    && ((PointsScreen) nav.screen()).scanner().hasKinds();
                        }
                    })
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            ((PointsScreen) nav.screen()).scanner().kind(step);
                        }
                    }));
        }

        keys.register(InputAction.of("points.snap", "help.points.snap").group(points).at(Place.MISSION, Place.MAP)
                .bind(KeyChord.of(73).shift())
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
        keys.register(InputAction.of("points.go", "help.points.go").group(points).at(Place.MISSION, Place.MAP)
                .bind(KeyChord.of(73)).exact()
                .when(new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return nav.screen() instanceof PointsScreen && ((PointsScreen) nav.screen()).scanner() != null;
                    }
                }).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        ((PointsScreen) nav.screen()).scanner().goToSeen();
                    }
                }));

        // The game's character sheets have this key too; Shift+/ stays theirs.
        keys.register(InputAction.of("road.mark", "help.road.mark").group(omenroad).at(Place.ROAD)
                .bind(KeyChord.of(76)).exact().when(on(nav, road)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        road.mark();
                    }
                }));
        keys.register(InputAction.of("road.marks.clear", "help.road.marks_clear").group(omenroad).at(Place.ROAD)
                .bind(KeyChord.of(76).ctrl().shift()).when(on(nav, road)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        road.clearMarks();
                    }
                }));
        keys.register(InputAction.of("road.summary", "help.road.summary").group(omenroad).at(Place.ROAD)
                .bind(KeyChord.of(62).ctrl()).when(on(nav, road)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        road.summary();
                    }
                }));

        keys.register(InputAction.of("hero", "help.hero").group(mission).at(Place.MISSION).bind(KeyChord.of(3).ctrl())
                .when(on(nav, battle))
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.goToHero();
                    }
                }));

        keys.register(InputAction.of("path", "help.path").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(66).shift()).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.path();
                    }
                }));
        // Bare, about where the cursor is; with Ctrl, about what the scanner last came to.
        keys.register(InputAction.of("glance.vitals", "help.glance.vitals").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(36)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.glance(wm.module.settings.Parts.GLANCE_VITALS, false);
                    }
                }));
        keys.register(InputAction.of("glance.vitals.target", "help.glance.vitals.target").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(36).ctrl()).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.glance(wm.module.settings.Parts.GLANCE_VITALS, true);
                    }
                }));
        keys.register(InputAction.of("glance.conditions", "help.glance.conditions").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(32)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.glance(wm.module.settings.Parts.GLANCE_CONDITIONS, false);
                    }
                }));
        keys.register(InputAction.of("glance.conditions.target", "help.glance.conditions.target").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(32).ctrl()).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.glance(wm.module.settings.Parts.GLANCE_CONDITIONS, true);
                    }
                }));
        keys.register(InputAction.of("glance.range", "help.glance.range").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(51)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.inRange(false);
                    }
                }));
        keys.register(InputAction.of("glance.range.target", "help.glance.range.target").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(51).ctrl()).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.inRange(true);
                    }
                }));
        keys.register(InputAction.of("glance.actions", "help.glance.actions").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(29)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.actions(false);
                    }
                }));
        keys.register(InputAction.of("glance.actions_all", "help.glance.actions_all").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(29).shift()).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.actions(true);
                    }
                }));
        keys.register(InputAction.of("glance.enemies", "help.glance.enemies").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(50)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.roster(false);
                    }
                }));
        keys.register(InputAction.of("glance.heroes", "help.glance.heroes").group(mission).at(Place.MISSION)
                .bind(KeyChord.of(30)).exact()
                .when(on(nav, battle)).yieldsToGame()
                .handle(new IntConsumer() {
                    @Override
                    public void accept(int digit) {
                        battle.roster(true);
                    }
                }));

        final GraphDir[] dirs = {GraphDir.UP, GraphDir.DOWN, GraphDir.LEFT, GraphDir.RIGHT};
        for (int i = 0; i < dirs.length; i++) {
            final GraphDir dir = dirs[i];
            String name = dir.name().toLowerCase(java.util.Locale.ROOT);
            keys.register(InputAction.of("skip." + name, "help.skip." + name).group(mission).at(Place.MISSION)
                    .bind(KeyChord.of(19 + i).shift())
                    .when(new java.util.function.BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return battle.walking();
                        }
                    })
                    .handle(new IntConsumer() {
                        @Override
                        public void accept(int digit) {
                            battle.skip(dir);
                        }
                    }));
        }

        // The screen offers the key help those that lead somewhere, by name (OverlandScreen.keys).
        int[] eighths = {51, 33, 32, 31, 52, 54, 29, 45}; // W E D C X Z A Q
        for (final boolean border : new boolean[] {false, true}) {
            for (int i = 0; i < eighths.length; i++) {
                final int eighth = i;
                KeyChord chord = KeyChord.of(eighths[i]);
                keys.register(InputAction.of(OverlandScreen.keyId(i, border), "screen.overland")
                        .named(new Supplier<String>() {
                            @Override
                            public String get() {
                                return Loc.get("ui", border ? "help.map.border" : "help.map.way", "way",
                                        Lands.eighthName(eighth));
                            }
                        })
                        .group(map).at(Place.MAP).bind(border ? chord.shift() : chord).exact()
                        .when(on(nav, overland)).yieldsToGame().unlisted()
                        .handle(new IntConsumer() {
                            @Override
                            public void accept(int digit) {
                                overland.step(eighth, border);
                            }
                        }));
            }
        }
        // S: the lands around on the map, what stands beside the tile on a mission's board; the game's own S pans.
        keys.register(InputAction.of("map.around", "help.map.around").group(points).at(Place.MISSION, Place.MAP)
                .bind(KeyChord.of(47))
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
