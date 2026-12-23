package wm.core.nav;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import wm.contracts.WmLog;

/**
 * The player's own lists of points: each holds categories of the mission's and
 * of the campaign map's points, and has keys of its own that step through them
 * all as one. The keys are {@link wm.core.input.KeyBindings}' affair, known by
 * the list's number, which is never given to another list.
 *
 * <p>Saved as one line, {@code next=5;1 mission=heroes map=heroes;4 mission=}.
 */
public final class QuickLists {
    /** One list, by place ("mission", "map") the categories it holds there. */
    public static final class Entry {
        public final int id;
        private final Map<String, Set<String>> holds = new LinkedHashMap<String, Set<String>>();

        private Entry(int id) {
            this.id = id;
        }

        public Set<String> in(String place) {
            Set<String> set = holds.get(place);
            if (set == null) {
                set = new LinkedHashSet<String>();
                holds.put(place, set);
            }
            return set;
        }
    }

    private final String defaults;
    private final List<Entry> entries = new ArrayList<Entry>();
    private int next;

    /** defaults: the lists everyone starts with, in the saved form. */
    public QuickLists(String defaults) {
        this.defaults = defaults;
        load(defaults);
    }

    public List<Entry> all() {
        return new ArrayList<Entry>(entries);
    }

    public Entry find(int id) {
        for (Entry e : entries) {
            if (e.id == id) {
                return e;
            }
        }
        return null;
    }

    public Entry add() {
        Entry e = new Entry(next++);
        entries.add(e);
        return e;
    }

    public void remove(Entry e) {
        entries.remove(e);
    }

    public void toggle(Entry e, String place, String category) {
        Set<String> in = e.in(place);
        if (!in.remove(category)) {
            in.add(category);
        }
    }

    public boolean isDefault() {
        QuickLists first = new QuickLists(defaults);
        first.next = next;
        return save().equals(first.save());
    }

    /** Back to the lists everyone starts with. */
    public void reset() {
        load(defaults);
    }

    /** From the saved form; nothing saved is the defaults. */
    public void load(String saved) {
        entries.clear();
        next = 1;
        for (String part : (saved.isEmpty() ? defaults : saved).split(";")) {
            try {
                read(part);
            } catch (IllegalArgumentException e) {
                WmLog.error("quick lists: passed over an unreadable one, " + part, e);
            }
        }
    }

    private void read(String part) {
        String[] words = part.trim().split(" ");
        if (words[0].startsWith("next=")) {
            next = Math.max(next, Integer.parseInt(words[0].substring(5)));
            return;
        }
        Entry e = new Entry(Integer.parseInt(words[0]));
        if (find(e.id) != null) {
            throw new IllegalArgumentException("two of one number");
        }
        for (int i = 1; i < words.length; i++) {
            int eq = words[i].indexOf('=');
            if (eq > 0) {
                e.in(words[i].substring(0, eq)).addAll(split(words[i].substring(eq + 1)));
            }
        }
        entries.add(e);
        next = Math.max(next, e.id + 1);
    }

    public String save() {
        StringBuilder out = new StringBuilder("next=").append(next);
        for (Entry e : entries) {
            out.append(';').append(e.id);
            for (Map.Entry<String, Set<String>> held : e.holds.entrySet()) {
                if (!held.getValue().isEmpty()) {
                    out.append(' ').append(held.getKey()).append('=').append(join(held.getValue()));
                }
            }
        }
        return out.toString();
    }

    private static String join(Collection<String> all) {
        StringBuilder out = new StringBuilder();
        for (String one : all) {
            out.append(out.length() > 0 ? "," : "").append(encode(one));
        }
        return out.toString();
    }

    private static List<String> split(String joined) {
        List<String> out = new ArrayList<String>();
        for (String one : joined.split(",")) {
            if (!one.isEmpty()) {
                out.add(decode(one));
            }
        }
        return out;
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
