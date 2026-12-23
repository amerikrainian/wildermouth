package wm.module.screens;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.badlogic.gdx.scenes.scene2d.ui.TextField;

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
 * name, the keys, the categories it holds in a mission and on the map, and the
 * keywords that bring in whatever has such a name. Escape or Backspace goes
 * back a page.
 */
public final class ListsScreen extends AccessScreen {
    private final HostServices host;
    private final GraphNavigator nav;
    private final KeysScreen keys;
    private final Lists lists;

    private boolean open;
    private QuickLists.Entry list; // null: all of them
    private TextField name;
    private TextField word;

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
        leave();
        nav.focusNode(listId(left), true, true);
    }

    private void leave() {
        list = null;
        MenuField.clear();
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

    private void show(final QuickLists.Entry e) {
        list = e;
        name = MenuField.make(e.name(), new Consumer<String>() {
            @Override
            public void accept(String typed) {
                lists.rename(e, typed);
            }
        }, null);
        word = MenuField.make("", new Consumer<String>() {
            @Override
            public void accept(String typed) {
            }
        }, new Runnable() {
            @Override
            public void run() {
                addWord();
            }
        });
        nav.focusNode(id("name"), true, true);
    }

    private void addWord() {
        String typed = word.getText().trim();
        if (typed.isEmpty()) {
            return;
        }
        boolean added = lists.addWord(list, typed);
        word.setText("");
        nav.settleField();
        host.speech().speak(Loc.get("ui", added ? "lists.word_added" : "lists.word_there", "word", typed), true);
    }

    private void page(GraphBuilder b, MenuNodes menu) {
        menu.field(id("name"), Loc.get("ui", "lists.name"), name);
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
        b.pushContext(Loc.get("ui", "lists.words"));
        for (final String has : list.words()) {
            menu.button(id("word", has), Loc.get("ui", "keys.remove", "key", has), new Runnable() {
                @Override
                public void run() {
                    lists.removeWord(list, has);
                    host.speech().speak(Loc.get("ui", "keys.removed", "key", has), true);
                    nav.focusNode(id("word"), true);
                }
            });
        }
        menu.field(id("word"), Loc.get("ui", "lists.add_word"), word);
        b.popContext();
        menu.button(id("delete"), Loc.get("ui", "lists.delete"), new Runnable() {
            @Override
            public void run() {
                String gone = lists.name(list);
                lists.delete(list);
                leave();
                host.speech().speak(Loc.get("ui", "lists.deleted", "list", gone), true);
                nav.focusNode(id("add"), true);
            }
        });
    }
}
