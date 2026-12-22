package wm.core.nav;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import wm.contracts.WmLog;
import wm.contracts.speech.SpeechPipeline;

/**
 * Poll-and-diff screen stack: every frame, resolve which registered screens
 * are active against live game state, attach the navigator to the top one
 * (highest layer; later registration breaks ties), and let it ensure focus. A
 * screen that leaves the active set entirely drops its cursor state; a
 * covered-but-active screen keeps it and restores in place, unless what it
 * reads was replaced meanwhile.
 */
public final class ScreenManager {
    private final GraphNavigator nav;
    private final SpeechPipeline speech;
    private final List<AccessScreen> screens = new ArrayList<AccessScreen>();
    private final Set<AccessScreen> previouslyActive = new HashSet<AccessScreen>();
    private AccessScreen current;
    private Object currentOccasion;
    // What each active screen read when it was last the current one.
    private final Map<AccessScreen, Object> read = new HashMap<AccessScreen, Object>();
    private boolean nameDue; // it had no name yet when it opened

    // The current screen has gone and has more to come: nothing is attached, and keys wait.
    private static final long HOLD_LIMIT_NANOS = 2000000000L;
    private boolean holding;
    private long heldSince;
    private LongSupplier clock = new LongSupplier() {
        @Override
        public long getAsLong() {
            return System.nanoTime();
        }
    };

    public ScreenManager(GraphNavigator nav, SpeechPipeline speech) {
        this.nav = nav;
        this.speech = speech;
    }

    public void register(AccessScreen screen) {
        screens.add(screen);
    }

    public AccessScreen current() {
        return current;
    }

    /** The navigator owns the keyboard while an access screen is attached. */
    public boolean ownsKeyboard() {
        return current != null;
    }

    /** Between a screen that has gone and what it leads to: no key has anything to act on. */
    public boolean holding() {
        return holding;
    }

    /** Tests substitute their own. */
    void setClock(LongSupplier nanos) {
        clock = nanos;
    }

    // Anything opening above (a popup) is what comes next; only the screen beneath it all waits, and not for ever.
    private boolean holds(AccessScreen top, Set<AccessScreen> active) {
        if (top == null || current == null || top == current || active.contains(current)
                || top.layer() >= current.layer() || !top.waitsBeneath() || !safeMoreToCome(current)) {
            return false;
        }
        long now = clock.getAsLong();
        if (!holding) {
            holding = true;
            heldSince = now;
            nav.attach(null);
        }
        return now - heldSince < HOLD_LIMIT_NANOS;
    }

    public void tick() {
        AccessScreen top = null;
        Set<AccessScreen> active = new HashSet<AccessScreen>();
        for (AccessScreen s : screens) {
            if (safeIsActive(s)) {
                active.add(s);
                if (top == null || s.layer() >= top.layer()) {
                    top = s;
                }
            }
        }

        // Screens that left the active set drop their cursor state.
        for (AccessScreen s : previouslyActive) {
            if (!active.contains(s)) {
                nav.screenClosed(s);
                read.remove(s);
            }
        }
        previouslyActive.clear();
        previouslyActive.addAll(active);

        if (holds(top, active)) {
            return;
        }
        boolean held = holding;
        holding = false;
        if (held) {
            WmLog.info("waited " + (clock.getAsLong() - heldSince) / 1000000 + " ms after " + current.key() + " for "
                    + (top == null ? "nothing" : top.key()));
        }

        Object occasion = top != null ? safeOccasion(top) : null;
        if (top != null && top == current
                && (held || !same(occasion, currentOccasion))) {
            // The same screen now reads something else: closed and opened again.
            currentOccasion = occasion;
            nav.reopen(top);
            announce(top);
        } else if (top != null && current != null && top != current && !held
                && top.takesOver(current, currentOccasion)) {
            current = top;
            currentOccasion = occasion;
            nav.handOver(top);
        } else if (top != current) {
            if (read.containsKey(top) && !same(occasion, read.get(top))) {
                nav.screenClosed(top); // what it read was replaced while covered: no place in it to go back to
            }
            current = top;
            currentOccasion = occasion;
            nav.attach(top);
            nameDue = false;
            if (top != null) {
                announce(top);
            }
        } else if (nameDue && top != null) {
            // Opened before the game had filled it in: its name goes ahead of its first line.
            if (nav.hasFocus()) {
                nameDue = false;
            } else {
                announce(top);
            }
        }
        if (current != null) {
            read.put(current, currentOccasion);
        }
        nav.ensureFocus();
    }

    private static boolean same(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    // A new screen supersedes what is being said. A quiet landing covers the returning screen's name too.
    private void announce(AccessScreen s) {
        boolean quiet = nav.quietLandingPending();
        String name = quiet ? null : s.screenName();
        nameDue = !quiet && name == null;
        if (name != null) {
            speech.speak(name, true);
        }
    }

    private static Object safeOccasion(AccessScreen s) {
        try {
            return s.occasion();
        } catch (Throwable t) {
            WmLog.error("occasion threw for screen " + s.key() + "; treating as unchanged", t);
            return null;
        }
    }

    private static boolean safeMoreToCome(AccessScreen s) {
        try {
            return s.moreToCome();
        } catch (Throwable t) {
            WmLog.error("moreToCome threw for screen " + s.key() + "; treating as finished", t);
            return false;
        }
    }

    private static boolean safeIsActive(AccessScreen s) {
        try {
            return s.isActive();
        } catch (Throwable t) {
            WmLog.error("isActive threw for screen " + s.key() + "; treating as inactive", t);
            return false;
        }
    }
}
