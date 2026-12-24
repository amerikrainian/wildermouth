package wm.core.buffers;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import wm.contracts.speech.SpeechPipeline;
import wm.contracts.speech.TextFilter;
import wm.core.settings.Announcements;

/**
 * What happened, as it was spoken: the lines the game's own events produce
 * (a banner, a roll's results, a die's outcome, a phase turning over, a
 * notification) are heard once and gone, so whoever speaks one says it
 * through here and it is kept for the log buffer to review. Echoes of the
 * player's own navigation (a focus readout, "selected", a typed character)
 * are not events and go straight to the pipeline. Bounded: the oldest lines
 * fall off. A line repeated back to back (the same refusal banner on every
 * retry) is kept once. Every line names its event ({@link Announcements#event}),
 * whose settings say whether it is spoken and whether it is kept.
 */
public final class EventLog {
    private static final int CAPACITY = 300;

    private final SpeechPipeline speech;
    private final Announcements announcements;
    private final LinkedList<String> lines = new LinkedList<String>();
    private final LinkedList<String> trace = new LinkedList<String>();

    public EventLog(SpeechPipeline speech, Announcements announcements) {
        this.speech = speech;
        this.announcements = announcements;
    }

    /** Speak the line of event as {@link SpeechPipeline#speak} would, and keep it, as its settings say. */
    public void say(String event, String text, boolean interrupt) {
        say(event, null, text, interrupt);
    }

    /** The same, of something that befell one of side: neither spoken nor kept where the player hears of none of theirs. */
    public void say(String event, String side, String text, boolean interrupt) {
        trace.add("[" + event + (side == null ? "" : ", " + side) + "] " + text);
        if (trace.size() > 60) {
            trace.removeFirst();
        }
        if (text == null || !announcements.hears(event, side)) {
            return; // every part of the line was silenced
        }
        if (announcements.announces(event)) {
            speech.speak(text, interrupt);
        }
        keep(event, text);
    }

    /** Keep the line without speaking it, as its settings say: something else is about to say the same. */
    public void keep(String event, String text) {
        if (text == null) {
            return;
        }
        if (!announcements.logs(event) || TextFilter.clean(text).isEmpty()
                || (!lines.isEmpty() && lines.getLast().equals(text))) {
            return;
        }
        lines.add(text);
        if (lines.size() > CAPACITY) {
            lines.removeFirst();
        }
    }

    /** Oldest first; the log buffer follows the latest. */
    public List<String> lines() {
        return new ArrayList<String>(lines);
    }

    /** The dev driver's view: the latest lines, heard or not, each with its event and whose it is. */
    public String devDump() {
        StringBuilder sb = new StringBuilder();
        for (String line : trace) {
            sb.append(line).append('\n');
        }
        trace.clear();
        return sb.length() == 0 ? "no events" : sb.toString();
    }

    public void clear() {
        lines.clear();
    }
}
