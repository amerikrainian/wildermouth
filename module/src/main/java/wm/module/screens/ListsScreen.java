package wm.module.screens;

import java.util.function.BooleanSupplier;

import wm.contracts.HostServices;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.input.InputAction;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.nav.QuickLists;
import wm.module.Lists;

/**
 * The quick lists, to change: each with its keys, and on a page of its own the
 * keys and the categories it holds in a mission and on the map. Escape or
 * Backspace goes back a page.
 */
public final class ListsScreen extends AccessScreen {
    private final HostServices host;
    private final GraphNavigator nav;
    private final KeysScreen keys;
    private final Lists lists;

    private boolean open;
    private QuickLists.Entry list; // null: all of them

    public ListsScreen(HostServices host, GraphNavigator nav, KeysScreen keys, Lists lists) {
        this.host = host;
        this.nav = nav;
        this.keys = keys;
        this.lists = lists;
    }

    public void open() {
        list = null;
        open = true;
    }

    @Override
    public String key() {
        return "lists";
    }

    @Override
    public boolean isActive() {
        return open;
    }

    @Override
    public int layer() {
        return 52; // over the mod menu, under the keys of a list
    }

    @Override
    public String screenName() {
        return Loc.get("ui", "menu.lists");
    }

    @Override
    public boolean exclusive() {
        return true;
    }

    @Override
    public boolean onCancel() {
        back();
        return true;
    }

    private void back() {
        if (list == null) {
            open = false;
            return;
        }
        QuickLists.Entry left = list;
        list = null;
        nav.focusNode(listId(left), true, true);
    }

    private static ControlId listId(QuickLists.Entry e) {
        return ControlId.structural(CompositeKey.of("lists", e.id));
    }

    private static ControlId id(Object... parts) {
        Object[] all = new Object[parts.length + 1];
        all[0] = "lists";
        System.arraycopy(parts, 0, all, 1, parts.length);
        return ControlId.structural(CompositeKey.of(all));
    }

    @Override
    public void build(GraphBuilder b) {
        b.beginStop(CompositeKey.of("lists", list == null ? 0 : list.id));
        MenuNodes menu = new MenuNodes(b, new Runnable() {
            @Override
            public void run() {
                back();
            }
        });
        if (list == null) {
            all(menu);
        } else {
            b.pushContext(lists.name(list));
            page(b, menu);
            b.popContext();
        }
    }

    private void all(MenuNodes menu) {
        for (final QuickLists.Entry e : lists.lists().all()) {
            menu.button(listId(e), Loc.get("ui", "help.row", "label", lists.name(e), "keys",
                    KeysScreen.keysOf(lists.action(e, 1))), new Runnable() {
                        @Override
                        public void run() {
                            show(e);
                        }
                    });
        }
        menu.button(id("add"), Loc.get("ui", "lists.add"), new Runnable() {
            @Override
            public void run() {
                show(lists.add());
            }
        });
        if (!lists.isDefault()) {
            menu.button(id("reset"), Loc.get("ui", "lists.reset"), new Runnable() {
                @Override
                public void run() {
                    DropdownScreen.ask(Loc.get("ui", "lists.reset_ask"), Loc.get("ui", "lists.reset_done"),
                            new Runnable() {
                                @Override
                                public void run() {
                                    lists.reset();
                                }
                            });
                }
            });
        }
    }

    private void show(QuickLists.Entry e) {
        list = e;
        nav.focusNode(id("key", 1), true, true);
    }

    private void page(GraphBuilder b, MenuNodes menu) {
        for (final int step : new int[] {1, -1}) {
            final InputAction action = lists.action(list, step);
            menu.button(id("key", step), Loc.get("ui", step > 0 ? "lists.key_next" : "lists.key_prev", "keys",
                    KeysScreen.keysOf(action)), new Runnable() {
                        @Override
                        public void run() {
                            keys.open(action);
                        }
                    });
        }
        for (final String place : new String[] {Lists.MISSION, Lists.MAP}) {
            b.pushContext(Loc.get("ui", place.equals(Lists.MISSION) ? "lists.mission" : "lists.map"));
            for (final String category : Lists.categories(place)) {
                menu.toggle(id("holds", place, category), Lists.category(place, category), new BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return list != null && list.in(place).contains(category);
                    }
                }, new Runnable() {
                    @Override
                    public void run() {
                        lists.toggle(list, place, category);
                    }
                });
            }
            b.popContext();
        }
        menu.button(id("delete"), Loc.get("ui", "lists.delete"), new Runnable() {
            @Override
            public void run() {
                String name = lists.name(list);
                lists.delete(list);
                list = null;
                host.speech().speak(Loc.get("ui", "lists.deleted", "list", name), true);
                nav.focusNode(id("add"), true);
            }
        });
    }
}
