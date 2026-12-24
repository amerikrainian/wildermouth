package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.badlogic.gdx.Gdx;

import wm.contracts.HostServices;
import wm.contracts.WmLog;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphAnnouncer;
import wm.core.graph.GraphBuilder;
import wm.core.graph.GraphNode;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.core.settings.Announcements;
import wm.core.settings.BoolSetting;
import wm.core.settings.CategorySetting;
import wm.core.settings.ChoiceSetting;
import wm.core.settings.IntSetting;
import wm.core.settings.PartOrder;
import wm.core.settings.Setting;
import wm.core.settings.StringSetting;
import wm.core.settings.VolumeSetting;
import wm.module.ModVersion;
import wm.module.settings.ModSettings;
import wm.module.sound.BoardSounds;

/**
 * The mod's menu (Ctrl+Shift+M anywhere): a hub — the settings, the sounds, the keys, the quick lists, the change
 * log, the latest release — and the settings tree under it, one page per
 * category. Enter opens a page; Escape or Backspace goes back one page, and
 * from the hub closes the menu. A page of a readout's parts lists one row per
 * part, in the order they speak: the part's on/off toggle, then Move up and
 * Move down (focus stays on the button, so it can be pressed again), then
 * Configure when the part has settings of its own.
 */
public final class ModMenuScreen extends AccessScreen {
    private static final String RELEASE_URL = "https://github.com/amerikrainian/wildermouth/releases/latest";
    private static final String CHANGELOG_URL = "https://github.com/amerikrainian/wildermouth/blob/main/CHANGELOG.md";

    private final HostServices host;
    private final GraphNavigator nav;
    private final KeysScreen keys;
    private final ListsScreen lists;
    private final BoardSounds sounds;

    private boolean open;
    // The pages opened from the hub, outermost first; empty = the hub.
    private final List<CategorySetting> pages = new ArrayList<CategorySetting>();

    public ModMenuScreen(HostServices host, GraphNavigator nav, KeysScreen keys, ListsScreen lists,
            BoardSounds sounds) {
        this.host = host;
        this.nav = nav;
        this.keys = keys;
        this.lists = lists;
        this.sounds = sounds;
    }

    public void toggle() {
        if (open) {
            open = false;
            return;
        }
        pages.clear();
        open = true;
    }

    /** Open the page that arranges what this node says, in its place in the menu; nothing for a node with none. */
    public void configure(GraphNode node) {
        String readout = node == null ? null : Announcements.id(GraphAnnouncer.readoutOf(node));
        CategorySetting page = readout == null ? null : ModSettings.get().announcements.page(readout);
        if (open || page == null) {
            return;
        }
        pages.clear();
        pages.add(ModSettings.get().settings.root);
        pages.add(page.parent());
        pages.add(page);
        open = true;
        landing = page;
    }

    // Opened straight at a page: the focus can go to its first setting only once the menu is the screen.
    private CategorySetting landing;

    // What the control buffer shows of the kind of thing a page is of; from there, the page itself again.
    private static CategorySetting other(CategorySetting page) {
        Announcements all = ModSettings.get().announcements;
        String group = page.parent() == null ? null : page.parent().key;
        if (Announcements.TILES.equals(group) || Announcements.MAP.equals(group) || Announcements.READOUTS.equals(group)) {
            return all.page(Announcements.BUFFERS + "." + page.key);
        }
        return null;
    }

    @Override
    public String key() {
        return "mod-menu";
    }

    @Override
    public boolean isActive() {
        return open;
    }

    @Override
    public int layer() {
        return 50; // over every game-backed screen; a choice's list and the key help open over it
    }

    @Override
    public String screenName() {
        return Loc.get("ui", "menu.title", "version", ModVersion.current());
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
        if (pages.isEmpty()) {
            open = false;
            return;
        }
        CategorySetting left = pages.remove(pages.size() - 1);
        nav.focusNode(entryId(left), true, true);
    }

    private void openPage(CategorySetting page) {
        pages.add(page);
        List<Setting> shown = page.shown();
        if (!shown.isEmpty()) {
            nav.focusNode(firstId(page, shown.get(0)), true, true);
        }
    }

    @Override
    public void build(GraphBuilder b) {
        b.beginStop(CompositeKey.of("menu", pages.size()));
        if (landing != null) {
            nav.focusNode(firstId(landing, landing.shown().get(0)), true);
            landing = null;
        }
        if (pages.isEmpty()) {
            hub(b);
            return;
        }
        CategorySetting page = pages.get(pages.size() - 1);
        b.pushContext(page.label());
        if (page.partOrder != null || page.resettable) {
            resetButton(b, page);
        }
        final CategorySetting other = other(page);
        if (other != null) {
            button(b, entryId(other), Setting.loc("settings.in_buffer"), new Runnable() {
                @Override
                public void run() {
                    openPage(other);
                }
            });
        }
        String section = null;
        for (Setting s : page.shown()) {
            String its = s.section == null ? null : s.section.get();
            if (its == null ? section != null : !its.equals(section)) {
                if (section != null) {
                    b.popContext();
                }
                b.setRegion(its); // Alt+Up and Alt+Down go from one to the next
                if (its != null) {
                    b.pushContext(its);
                }
                section = its;
            }
            if (page.partOrder != null && page.partOrder.defaults().contains(s.key)) {
                partRow(b, page, (CategorySetting) s);
            } else {
                control(b, s);
            }
        }
        if (section != null) {
            b.popContext();
            b.setRegion(null);
        }
        b.popContext();
    }

    // ---- the hub ----

    private void hub(GraphBuilder b) {
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "settings")), Setting.loc("menu.settings"),
                new Runnable() {
                    @Override
                    public void run() {
                        openPage(ModSettings.get().settings.root);
                    }
                });
        final CategorySetting board = ModSettings.get().sounds.page;
        button(b, entryId(board), labelOf(board), new Runnable() {
            @Override
            public void run() {
                openPage(board);
            }
        });
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "keys")), Setting.loc("menu.keys"),
                new Runnable() {
                    @Override
                    public void run() {
                        keys.open();
                    }
                });
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "lists")), Setting.loc("menu.lists"),
                new Runnable() {
                    @Override
                    public void run() {
                        lists.open();
                    }
                });
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "changelog")), Setting.loc("menu.changelog"),
                browse(CHANGELOG_URL));
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "release")), Setting.loc("menu.release"),
                browse(RELEASE_URL));
        button(b, ControlId.structural(CompositeKey.of("menu", "hub", "close")), Setting.loc("menu.close"),
                new Runnable() {
                    @Override
                    public void run() {
                        open = false;
                    }
                });
    }

    private Runnable browse(final String url) {
        return new Runnable() {
            @Override
            public void run() {
                boolean opened = false;
                try {
                    opened = Gdx.net.openURI(url);
                } catch (Throwable t) {
                    WmLog.error("menu: opening " + url + " failed", t);
                }
                if (!opened) {
                    WmLog.error("menu: the system would not open " + url, null);
                }
                host.speech().speak(Loc.get("ui", opened ? "menu.opened" : "menu.open_failed"), true);
            }
        };
    }

    // ---- a page's controls ----

    private ControlId entryId(Setting s) {
        return ControlId.referenced(s, CompositeKey.of("menu", "entry", s.path()));
    }

    // The node a page lands on for its first shown setting: a part row's toggle.
    private ControlId firstId(CategorySetting page, Setting first) {
        return page.partOrder != null && page.partOrder.defaults().contains(first.key)
                ? ControlId.referenced(first, CompositeKey.of("menu", "part", first.path(), "speak"))
                : entryId(first);
    }

    private void control(GraphBuilder b, final Setting s) {
        if (s instanceof CategorySetting) {
            button(b, entryId(s), labelOf(s), new Runnable() {
                @Override
                public void run() {
                    openPage((CategorySetting) s);
                }
            });
        } else if (s instanceof BoolSetting) {
            toggle(b, entryId(s), labelOf(s), (BoolSetting) s);
        } else if (s instanceof IntSetting) {
            final IntSetting n = (IntSetting) s;
            slider(b, n, new Supplier<String>() {
                @Override
                public String get() {
                    return n.percent ? Loc.get("ui", "value.percent", "value", n.get()) : String.valueOf(n.get());
                }
            }, new IntConsumer() {
                @Override
                public void accept(int steps) {
                    n.adjust(steps);
                }
            });
        } else if (s instanceof VolumeSetting) {
            final VolumeSetting v = (VolumeSetting) s;
            slider(b, v, new Supplier<String>() {
                @Override
                public String get() {
                    return Loc.get("ui", "value.percent", "value", v.get());
                }
            }, new IntConsumer() {
                @Override
                public void accept(int steps) {
                    v.adjust(steps);
                }
            });
        } else if (s instanceof ChoiceSetting) {
            dropdown(b, (ChoiceSetting) s);
        } else if (!(s instanceof StringSetting)) {
            WmLog.error("menu: no control for setting " + s.path() + " (" + s.getClass().getSimpleName() + ")", null);
        }
    }

    private static Supplier<String> labelOf(final Setting s) {
        return new Supplier<String>() {
            @Override
            public String get() {
                return s.label();
            }
        };
    }

    private void button(GraphBuilder b, ControlId id, Supplier<String> label, Runnable run) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(label, AnnouncementKinds.LABEL));
        vt.onActivate = run;
        add(b, id, vt);
    }

    // Every control goes back a page on Backspace, as Escape does.
    private void add(GraphBuilder b, ControlId id, NodeVtable vt) {
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                back();
            }
        };
        b.addItem(id, vt);
    }

    private static String onOff(boolean on) {
        return Loc.get("ui", on ? "state.checked" : "state.unchecked");
    }

    // A readout's own setting is marked only where it departs from the
    // global one; following it is the rule.
    private static String toggleValue(BoolSetting s) {
        String v = onOff(s.get());
        return s.fallback() != null && !s.inherits() ? Loc.get("ui", "settings.custom", "value", v) : v;
    }

    private void toggle(GraphBuilder b, ControlId id, Supplier<String> label, final BoolSetting s) {
        toggleNode(b, id, label, s, null);
    }

    private void toggleNode(GraphBuilder b, ControlId id, Supplier<String> label, final BoolSetting s,
            NodeAnnouncement extra) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TOGGLE;
        Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                return toggleValue(s);
            }
        };
        List<NodeAnnouncement> parts = new ArrayList<NodeAnnouncement>();
        parts.add(NodeAnnouncement.kinded(label, AnnouncementKinds.LABEL));
        parts.add(NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        if (extra != null) {
            parts.add(extra);
        }
        vt.announcements = parts;
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                s.toggle();
            }
        };
        vt.stateText = value;
        add(b, id, vt);
    }

    // One of the sounds' is heard on Enter as it is set, and has what it stands for to review.
    private void slider(GraphBuilder b, final Setting s, Supplier<String> value, final IntConsumer step) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.SLIDER;
        vt.onActivate = sounds.preview(s);
        final String about = ModSettings.get().sounds.about(s);
        if (about != null) {
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Arrays.asList(Loc.get("ui", about));
                }
            };
        }
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(labelOf(s), AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        vt.onAdjust = new NodeVtable.Adjust() {
            @Override
            public void adjust(int sign, boolean large) {
                step.accept(sign * (large ? 5 : 1));
            }
        };
        vt.stateText = value;
        add(b, entryId(s), vt);
    }

    private void dropdown(GraphBuilder b, final ChoiceSetting s) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.DROPDOWN;
        final Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                String label = s.chosen().label();
                return s.custom() ? Loc.get("ui", "settings.custom", "value", label) : label;
            }
        };
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(labelOf(s), AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                List<String> labels = new ArrayList<String>();
                for (ChoiceSetting.Option o : s.options()) {
                    labels.add(o.label());
                }
                DropdownScreen.open(s.label(), labels, s.index(), new IntConsumer() {
                    @Override
                    public void accept(int index) {
                        s.set(s.options().get(index).key);
                    }
                }, value);
            }
        };
        add(b, entryId(s), vt);
    }

    private void resetButton(GraphBuilder b, final CategorySetting page) {
        button(b, ControlId.referenced(page, CompositeKey.of("menu", "reset", page.path())), Setting.loc("settings.reset"),
                new Runnable() {
                    @Override
                    public void run() {
                        page.reset();
                        host.speech().speak(Loc.get("ui", "settings.reset_done"), true);
                    }
                });
    }

    // ---- a readout's part, as one row ----

    private void partRow(GraphBuilder b, final CategorySetting page, final CategorySetting part) {
        final PartOrder order = page.partOrder;
        b.pushContext(part, labelOf(part));
        b.startRow("part");

        Supplier<String> position = new Supplier<String>() {
            @Override
            public String get() {
                List<String> parts = order.order();
                return Loc.get("ui", "position", "index", parts.indexOf(part.key) + 1, "count", parts.size());
            }
        };
        BoolSetting speak = (BoolSetting) part.child("enabled");
        toggleNode(b, ControlId.referenced(part, CompositeKey.of("menu", "part", part.path(), "speak")), labelOf(part), speak,
                NodeAnnouncement.kinded(position, AnnouncementKinds.POSITION));
        moveButton(b, order, part, -1, "settings.move_up");
        moveButton(b, order, part, 1, "settings.move_down");
        if (part.shown().size() > 1) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.BUTTON;
            vt.announcements = Arrays.asList(
                    NodeAnnouncement.kinded(Setting.loc("settings.configure"), AnnouncementKinds.LABEL));
            vt.speaksOwnPosition = true;
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    openPage(part);
                }
            };
            add(b, ControlId.referenced(part, CompositeKey.of("menu", "part", part.path(), "configure")), vt);
        }
        b.endRow();
        b.popContext();
    }

    private void moveButton(GraphBuilder b, final PartOrder order, final CategorySetting part, final int by,
            String labelKey) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(Setting.loc(labelKey), AnnouncementKinds.LABEL));
        vt.speaksOwnPosition = true;
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (!order.move(part.key, by)) {
                    return; // already at that end
                }
                host.speech().speak(movedText(order.order(), part.key, (CategorySetting) part.parent()), true);
            }
        };
        add(b, ControlId.referenced(part, CompositeKey.of("menu", "part", part.path(), by < 0 ? "up" : "down")), vt);
    }

    // "Moved between hp and statuses", or before the first / after the last.
    private static String movedText(List<String> order, String key, CategorySetting page) {
        int at = order.indexOf(key);
        String before = at > 0 ? page.child(order.get(at - 1)).label() : null;
        String after = at < order.size() - 1 ? page.child(order.get(at + 1)).label() : null;
        if (before != null && after != null) {
            return Loc.get("ui", "settings.moved_between", "before", before, "after", after);
        }
        return before != null ? Loc.get("ui", "settings.moved_after", "before", before)
                : Loc.get("ui", "settings.moved_before", "after", after);
    }
}
