package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import wm.contracts.HostServices;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.input.InputAction;
import wm.core.input.KeyBindings;
import wm.core.input.KeyChord;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.GameKeys;

/**
 * The mod's keys, to change: the groups, the actions of one with the keys they
 * have, and one action's keys, each to replace or remove, with more to add.
 * Escape or Backspace goes back a page. For a new key the next press is taken
 * whole ({@link #capturing}), whatever it does otherwise; Escape gives up.
 */
public final class KeysScreen extends AccessScreen {
    private final HostServices host;
    private final GraphNavigator nav;
    private KeyBindings keys;

    private boolean open;
    private String group; // null: the groups
    private InputAction action; // null: the group's actions
    private boolean straight; // opened at the action, and closed from it
    private boolean capturing;
    private KeyChord replacing;

    public KeysScreen(HostServices host, GraphNavigator nav) {
        this.host = host;
        this.nav = nav;
    }

    public void setKeys(KeyBindings keys) {
        this.keys = keys;
    }

    public void open() {
        group = null;
        action = null;
        straight = false;
        open = true;
    }

    /** One action's keys, and back from there to what opened it. */
    public void open(InputAction of) {
        group = of.group();
        action = of;
        straight = true;
        open = true;
    }

    @Override
    public String key() {
        return "keys";
    }

    @Override
    public boolean isActive() {
        return open;
    }

    @Override
    public int layer() {
        return 53; // over the mod menu; a choice's list and the key help open over it
    }

    @Override
    public String screenName() {
        return Loc.get("ui", "menu.keys");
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
        if (group == null || straight) {
            open = false;
        } else if (action != null) {
            InputAction left = action;
            action = null;
            nav.focusNode(actionId(left), true, true);
        } else {
            String left = group;
            group = null;
            nav.focusNode(groupId(left), true, true);
        }
    }

    private static ControlId groupId(String of) {
        return ControlId.structural(CompositeKey.of("keys", "group", of));
    }

    private static ControlId actionId(InputAction of) {
        return ControlId.structural(CompositeKey.of("keys", "action", of.id));
    }

    private static ControlId keyId(int index, String what) {
        return ControlId.structural(CompositeKey.of("keys", "key", index, what));
    }

    private static final ControlId ADD = ControlId.structural(CompositeKey.of("keys", "add"));

    @Override
    public void build(GraphBuilder b) {
        b.beginStop(CompositeKey.of("keys", group == null ? "" : group, action == null ? "" : action.id));
        if (action != null) {
            b.pushContext(action.title());
            action(b);
            b.popContext();
        } else if (group != null) {
            b.pushContext(Loc.get("ui", group));
            actions(b);
            b.popContext();
        } else {
            groups(b);
        }
    }

    // ---- the pages ----

    private void groups(GraphBuilder b) {
        List<String> groups = new ArrayList<String>();
        boolean changed = false;
        for (InputAction a : keys.actions()) {
            changed |= !keys.isDefault(a);
            if (!groups.contains(a.group())) {
                groups.add(a.group());
            }
        }
        for (final String of : groups) {
            button(b, groupId(of), Loc.get("ui", of), new Runnable() {
                @Override
                public void run() {
                    group = of;
                    for (InputAction a : keys.actions()) {
                        if (of.equals(a.group())) {
                            nav.focusNode(actionId(a), true, true);
                            return;
                        }
                    }
                }
            });
        }
        if (changed) {
            button(b, ControlId.structural(CompositeKey.of("keys", "reset")), Loc.get("ui", "keys.reset_all"),
                    new Runnable() {
                        @Override
                        public void run() {
                            askReset();
                        }
                    });
        }
    }

    private void askReset() {
        final boolean[] did = {false};
        DropdownScreen.open(Loc.get("ui", "keys.reset_all_ask"),
                Arrays.asList(Loc.get("ui", "keys.no"), Loc.get("ui", "keys.yes")), -1, new IntConsumer() {
                    @Override
                    public void accept(int index) {
                        if (index == 1) {
                            keys.resetAll();
                            did[0] = true;
                        }
                    }
                }, new Supplier<String>() {
                    @Override
                    public String get() {
                        return Loc.get("ui", did[0] ? "keys.reset_all_done" : "keys.cancelled");
                    }
                });
    }

    private void actions(GraphBuilder b) {
        for (final InputAction a : keys.actions()) {
            if (!group.equals(a.group())) {
                continue;
            }
            button(b, actionId(a), Loc.get("ui", "help.row", "label", a.title(), "keys", keysOf(a)), new Runnable() {
                @Override
                public void run() {
                    action = a;
                    nav.focusNode(a.chords().isEmpty() ? ADD : keyId(0, "replace"), true, true);
                }
            });
        }
    }

    private void action(GraphBuilder b) {
        List<KeyChord> chords = action.chords();
        for (int i = 0; i < chords.size(); i++) {
            final KeyChord chord = chords.get(i);
            b.startRow("key");
            button(b, keyId(i, "replace"), Loc.get("ui", "keys.replace", "key", chord.display(9)), new Runnable() {
                @Override
                public void run() {
                    capture(chord);
                }
            });
            button(b, keyId(i, "remove"), Loc.get("ui", "keys.remove", "key", chord.display(9)), new Runnable() {
                @Override
                public void run() {
                    boolean can = keys.canRemove(action);
                    keys.remove(action, chord);
                    say(can ? "keys.removed" : "keys.last", "key", chord.display(9));
                    if (can) {
                        nav.focusNode(action.chords().isEmpty() ? ADD : keyId(0, "replace"), true);
                    }
                }
            });
            b.endRow();
        }
        button(b, ADD, Loc.get("ui", "keys.add"), new Runnable() {
            @Override
            public void run() {
                capture(null);
            }
        });
        if (!keys.isDefault(action)) {
            String defaults = keys.defaultsDisplay(action);
            button(b, ControlId.structural(CompositeKey.of("keys", "default")), defaults.isEmpty()
                    ? Loc.get("ui", "keys.reset_none") : Loc.get("ui", "keys.reset", "keys", defaults), new Runnable() {
                        @Override
                        public void run() {
                            reset();
                        }
                    });
        }
    }

    // A default another action has been given since stays with that one.
    private void reset() {
        List<String> said = new ArrayList<String>();
        for (KeyChord chord : keys.defaults(action)) {
            InputAction holder = keys.holder(action, chord);
            if (holder != null) {
                said.add(Loc.get("ui", "keys.reset_taken", "key", chord.display(9), "action", holder.title()));
            }
        }
        keys.reset(action);
        said.add(0, keysOf(action));
        host.speech().speak(sentences(said), true);
        nav.focusNode(action.chords().isEmpty() ? ADD : keyId(0, "replace"), false);
    }

    private static String keysOf(InputAction a) {
        String keys = a.keysDisplay();
        return keys.isEmpty() ? Loc.get("ui", "keys.none") : keys;
    }

    private void button(GraphBuilder b, ControlId id, final String label, Runnable run) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return label;
            }
        }, AnnouncementKinds.LABEL));
        vt.onActivate = run;
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                back();
            }
        };
        b.addItem(id, vt);
    }

    // ---- a new key ----

    private void capture(KeyChord old) {
        replacing = old;
        capturing = true;
        say("keys.press", "action", action.title());
    }

    /** Whether the next key pressed is to be the action's, not to do what it does. */
    public boolean capturing() {
        return open && capturing;
    }

    /** A key pressed while capturing. */
    public void take(int code, boolean shift, boolean ctrl, boolean alt) {
        if (!isKey(code)) {
            return; // a modifier, on the way to the key it goes with
        }
        KeyChord chord = KeyChord.of(code, shift, ctrl, alt);
        if (code == 111 && !shift && !ctrl && !alt) {
            capturing = false;
            say("keys.cancelled");
            return;
        }
        String name = chord.display(9);
        if (KeyBindings.has(action, chord)) {
            capturing = false; // it has this key: nothing changes
            say("keys.kept", "key", name);
            return;
        }
        InputAction holder = keys.holder(action, chord);
        if (holder != null) {
            say("keys.taken", "key", name, "action", holder.title());
            return;
        }
        capturing = false;
        keys.set(action, replacing, chord);
        List<String> said = new ArrayList<String>();
        said.add(Loc.get("ui", "keys.bound", "key", name));
        for (InputAction other : keys.elsewhere(action, chord)) {
            said.add(Loc.get("ui", "keys.also", "key", name, "action", other.title()));
        }
        List<String> covered = GameKeys.covered(action, chord);
        if (!covered.isEmpty()) {
            said.add(Loc.get("ui", "keys.game", "key", name, "action", Actors.join(covered)));
        }
        host.speech().speak(sentences(said), true);
    }

    // Not Shift, Ctrl, Alt or the Windows key by themselves, nor a lock, nor a key without a code.
    private static boolean isKey(int code) {
        return code > 0 && code != 59 && code != 60 && code != 129 && code != 130 && code != 57 && code != 58
                && code != 63 && code != 115 && code != 116 && code != 143;
    }

    private static String sentences(List<String> parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            out.append(out.length() > 0 ? ". " : "").append(part);
        }
        return out.toString();
    }

    private void say(String key, Object... vars) {
        host.speech().speak(Loc.get("ui", key, vars), true);
    }
}
