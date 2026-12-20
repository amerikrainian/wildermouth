package wm.module;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;


import wm.contracts.speech.SpeechPipeline;
import wm.core.buffers.Buffer;
import wm.core.buffers.BufferControls;
import wm.core.buffers.BufferManager;
import wm.core.buffers.EventLog;
import wm.core.buffers.NodeLines;
import wm.core.graph.ControlId;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;

/**
 * The mod's buffer roster and its review keys (Ctrl plus arrows): the focused
 * control's own lines, and the log of what happened, which follows its latest
 * line. Every buffer reads live on each keypress; a focus change re-homes
 * review to the control's own buffer. An empty buffer is skipped.
 */
final class Buffers {
    static final String CONTROL = "control";
    static final String LOG = "log";

    private final GraphNavigator nav;
    private final BufferManager manager = new BufferManager();
    private final List<Buffer> focusFed = new ArrayList<Buffer>();
    private ControlId homed;
    final BufferControls controls;

    Buffers(final GraphNavigator nav, final EventLog events, SpeechPipeline speech) {
        this.nav = nav;
        this.controls = new BufferControls(manager, speech);
        // The focused control's own lines: its head, then one per tooltip.
        focusFed(CONTROL, new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return NodeLines.lines(nav.focusedNode());
            }
        });
        // What happened, oldest first; switching to it lands on the latest.
        add(LOG, new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return events.lines();
            }
        }).followLatest = true;
    }

    private Buffer focusFed(String key, Supplier<List<String>> source) {
        Buffer buffer = add(key, source);
        focusFed.add(buffer);
        return buffer;
    }

    private Buffer add(final String key, Supplier<List<String>> source) {
        return manager.add(new Buffer(key, new Supplier<String>() {
            @Override
            public String get() {
                return Loc.get("ui", "buffer." + key);
            }
        }).source(source));
    }

    /** Per frame: a focus change (by key or by the game moving things) re-homes review. */
    void tick() {
        ControlId id = nav.focusedId();
        if (id == null ? homed == null : id.equals(homed)) {
            return;
        }
        homed = id;
        for (Buffer buffer : focusFed) {
            buffer.reset();
        }
        manager.setCurrent(CONTROL);
    }

    /** The dev driver's view: every buffer with its lines, the cursor marked. */
    String devDump() {
        StringBuilder sb = new StringBuilder();
        Buffer current = manager.current();
        for (Buffer buffer : manager.buffers()) {
            List<String> lines = buffer.lines();
            sb.append(buffer == current ? "> " : "  ").append(buffer.key).append(" (").append(lines.size())
                    .append(")\n");
            for (int i = 0; i < lines.size(); i++) {
                sb.append(buffer == current && i == buffer.position() ? "    * " : "      ")
                        .append(lines.get(i)).append('\n');
            }
        }
        return sb.toString();
    }
}
