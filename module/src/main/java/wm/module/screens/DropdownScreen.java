package wm.module.screens;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import wm.contracts.HostServices;
import wm.contracts.WmLog;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;

/**
 * A dropdown's open list: Enter on a dropdown control opens it over the
 * screen it sits on, landing on the value it holds. Enter on a value chooses
 * it and closes the list (the value held is left alone); Escape closes it
 * unchanged. Either way focus is
 * back on the dropdown, its landing taken quiet: after a choice the new value
 * is said, after Escape the dropdown is read again.
 */
public final class DropdownScreen extends AccessScreen {
    // Frames from closing to speaking: the list leaves the active set and the
    // covered screen re-attaches on the next tick, one more for good measure.
    private static final int SPEAK_AFTER = 2;

    private static DropdownScreen instance;

    private final HostServices host;
    private final GraphNavigator nav;

    private boolean open;
    private String label;
    private List<String> values = Collections.emptyList();
    private int chosen;
    private IntConsumer choose;
    private Supplier<String> value;

    private int speakIn;
    private boolean speakValue;
    private AccessScreen opener;

    public DropdownScreen(HostServices host, GraphNavigator nav) {
        this.host = host;
        this.nav = nav;
        instance = this;
    }

    /**
     * Open the list. values are the spoken choices in order, chosen the one
     * the control holds; choose applies an index; value reads the control's
     * value back once the choice has been applied.
     */
    public static void open(String label, List<String> values, int chosen, IntConsumer choose,
            Supplier<String> value) {
        DropdownScreen d = instance;
        d.label = label;
        d.values = values;
        d.chosen = chosen;
        d.choose = choose;
        d.value = value;
        d.opener = d.nav.screen();
        d.speakIn = 0;
        d.open = true;
    }

    /** A yes or no question, opening on no; done is said once a yes has been carried out. */
    public static void ask(String question, final String done, final Runnable yes) {
        final boolean[] did = {false};
        open(question, Arrays.asList(Loc.get("ui", "keys.no"), Loc.get("ui", "keys.yes")), -1, new IntConsumer() {
            @Override
            public void accept(int index) {
                if (index == 1) {
                    yes.run();
                    did[0] = true;
                }
            }
        }, new Supplier<String>() {
            @Override
            public String get() {
                return did[0] ? done : Loc.get("ui", "keys.cancelled");
            }
        });
    }

    @Override
    public String key() {
        return "dropdown";
    }

    @Override
    public boolean isActive() {
        return open;
    }

    @Override
    public int layer() {
        return 55; // over every game-backed screen, under the key help
    }

    @Override
    public String screenName() {
        return label;
    }

    @Override
    public boolean exclusive() {
        return true;
    }

    @Override
    public boolean onCancel() {
        close(false);
        return true;
    }

    @Override
    public void build(GraphBuilder b) {
        for (int i = 0; i < values.size(); i++) {
            final int index = i;
            final String text = values.get(i);
            NodeVtable vt = new NodeVtable();
            vt.announcements = Arrays.asList(
                    NodeAnnouncement.kinded(new Supplier<String>() {
                        @Override
                        public String get() {
                            return text;
                        }
                    }, AnnouncementKinds.LABEL),
                    NodeAnnouncement.kinded(new Supplier<String>() {
                        @Override
                        public String get() {
                            return index == chosen ? Loc.get("ui", "state.selected") : null;
                        }
                    }, AnnouncementKinds.SELECTED));
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    IntConsumer apply = choose;
                    close(true);
                    if (index == chosen) {
                        return; // the value held: re-applying it would rerun the change's side effects
                    }
                    try {
                        apply.accept(index);
                    } catch (Throwable t) {
                        WmLog.error("dropdown " + label + ": choosing " + text + " failed", t);
                    }
                }
            };
            // The SELECTED part is also where the list opens.
            b.addItem(ControlId.structural(CompositeKey.of("dropdown", i)), vt);
        }
    }

    private void close(boolean chose) {
        open = false;
        nav.quietNextLanding();
        speakValue = chose;
        speakIn = SPEAK_AFTER;
    }

    /** Per-frame, after the screen stack's tick. */
    public void tick() {
        if (speakIn <= 0 || --speakIn > 0) {
            return;
        }
        if (nav.screen() != opener) {
            return; // the choice brought up another screen (a warning): it announces itself
        }
        if (speakValue) {
            String now = value.get();
            if (now != null) {
                host.speech().speak(now, true);
            }
        } else {
            nav.readFocus();
        }
    }
}
