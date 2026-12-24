package wm.core.settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import wm.contracts.WmLog;
import wm.core.buffers.NodeLines;
import wm.core.graph.GraphAnnouncer;

/**
 * What the mod speaks, as parts the player can turn off and reorder (the
 * SayTheSpire2 model). A READOUT is one kind of thing spoken — a button's
 * focus line, a combatant's row, the hero buffer, an enemy-intent event —
 * declared with its parts in their default order. Each part has a global
 * "speak" setting ("announcements.hp.enabled") and, on every readout that
 * has it, a setting that follows the global one until the player sets it
 * ("readouts.combatant.hp.enabled"). A readout's order is saved on its page
 * ("readouts.combatant.order").
 *
 * <p>Parts are joined as SayTheSpire2 joins them: each part's text, its
 * suffix, a space. A part's suffix is a comma unless its part is declared
 * {@link #unsuffixed} (a name the rest runs on from: "Bandit 1 2"), wherever
 * the part lands; "include suffix punctuation" turns a part's comma off, on
 * the same global-then-readout terms as "speak".</p>
 *
 * <p>Readouts live in groups, one settings page each: {@link #READOUTS} (the
 * focus lines, read by the navigator through {@link GraphAnnouncer.PartPolicy}),
 * {@link #TILES}, {@link #MAP}, {@link #BUFFERS}, {@link #GLANCES}, {@link #EVENTS}. A readout is named
 * "group.key" ("events.intent"). Labels come from the "ui" locale table:
 * "part.&lt;part&gt;" and "&lt;group&gt;.&lt;key&gt;".</p>
 *
 * <p>A part may be worded in several ways ({@link #choice}), on the same
 * global-then-readout terms. The control buffer's pages follow nothing: what
 * is silenced in speech is still there to review.</p>
 */
public final class Announcements implements GraphAnnouncer.PartPolicy, NodeLines.Policy {
    public static final String READOUTS = "readouts";
    /** The board's tiles, a readout for each kind of thing on them. */
    public static final String TILES = "tiles";
    public static final String MAP = "map";
    public static final String BUFFERS = "buffers";
    public static final String GLANCES = "glances";
    public static final String EVENTS = "events";

    private static final class Readout {
        CategorySetting page;
        PartOrder order;
        final Map<String, BoolSetting> enabled = new HashMap<String, BoolSetting>();
        final Map<String, BoolSetting> includeSuffix = new HashMap<String, BoolSetting>();
        BoolSetting announce;
        BoolSetting log;
        final Map<String, ChoiceSetting> choices = new HashMap<String, ChoiceSetting>();
        ChoiceSetting names;
        final Map<String, BoolSetting> whose = new LinkedHashMap<String, BoolSetting>();
    }

    private static final class Choice {
        String key;
        List<ChoiceSetting.Option> options;
        String first;
    }

    /** What follows a part's text before the next part, unless the part has none or the player turned it off. */
    public static final String SUFFIX = ",";

    private final Set<String> unsuffixed = new HashSet<String>();
    private final Set<String> offByDefault = new HashSet<String>();
    private final Set<String> runsOn = new HashSet<String>();
    private final Map<String, Choice> choices = new HashMap<String, Choice>();

    private final CategorySetting root;
    private final CategorySetting global;
    private final Map<String, Readout> readouts = new LinkedHashMap<String, Readout>();
    private final Set<String> warned = new HashSet<String>();

    /** Add the announcement pages to the settings root. */
    public Announcements(CategorySetting root) {
        this.root = root;
        this.global = root.add(new CategorySetting("announcements", Setting.loc("settings.announcements")));
    }

    /** The global page of a part, made on first use. */
    public CategorySetting part(String part) {
        CategorySetting page = global.category(part, Setting.loc("part." + part));
        if (page.child("enabled") == null) {
            page.add(new BoolSetting("enabled", Setting.loc("settings.speak"), !offByDefault.contains(part)))
                    .sortPriority = -1;
            if (!unsuffixed.contains(part)) {
                page.add(new BoolSetting("include_suffix", Setting.loc("settings.include_suffix"), true));
            }
        }
        return page;
    }

    /** Declare part as one not spoken until the player turns it on, before any readout uses it. */
    public void offByDefault(String part) {
        if (global.child(part) != null) {
            throw new IllegalStateException("part " + part + " is already in use");
        }
        offByDefault.add(part);
    }

    /** Declare part as one with no suffix, before any readout uses it: what follows runs on from it. */
    public void unsuffixed(String part) {
        if (global.child(part) != null) {
            throw new IllegalStateException("part " + part + " is already in use");
        }
        unsuffixed.add(part);
    }

    /** Declare part as one that runs on from the part before it: "Gorgon 2x2". */
    public void runsOn(String part) {
        runsOn.add(part);
    }

    @Override
    public boolean joins(String part) {
        return runsOn.contains(part);
    }

    /** Declare the ways part can be worded, the first being the default, before any readout uses it. */
    public void choice(String part, String key, List<ChoiceSetting.Option> options) {
        Choice c = new Choice();
        c.key = key;
        c.options = options;
        c.first = options.get(0).key;
        choices.put(part, c);
        part(part).add(new ChoiceSetting(key, Setting.loc("settings." + key), options, c.first));
    }

    /** The way part is worded in readout id; null for a part with one way, or an id that is none. */
    public String chosen(String id, String part) {
        Choice c = choices.get(part);
        if (c == null) {
            return null;
        }
        Readout r = id == null ? null : readouts.get(id);
        ChoiceSetting s = r == null ? null : r.choices.get(part);
        return (s != null ? s : (ChoiceSetting) part(part).child(c.key)).get();
    }

    /** Declare parts of a readout as ones not spoken there until the player turns them on there. */
    public void off(String id, String... parts) {
        for (String part : parts) {
            readouts.get(id).enabled.get(part).offHere();
        }
    }

    /** The page of a readout, or null. */
    public CategorySetting page(String id) {
        Readout r = readouts.get(id);
        return r == null ? null : r.page;
    }

    /** The full id of a node's readout: one of {@link #READOUTS} is named by its key alone. */
    public static String id(String readout) {
        return readout == null || readout.indexOf('.') >= 0 ? readout : READOUTS + "." + readout;
    }

    // ---- the control buffer: pages of their own, that follow no other ----

    /** Declare what the control buffer holds of one kind of thing, in order; hidden: those left out until asked for. */
    public CategorySetting buffer(String key, List<String> parts, String... hidden) {
        Readout r = new Readout();
        r.page = group(BUFFERS).add(new CategorySetting(key, Setting.loc(BUFFERS + "." + key)));
        r.order = PartOrder.attach(r.page, parts);
        for (String p : parts) {
            CategorySetting partPage = r.page.add(new CategorySetting(p, Setting.loc("part." + p)));
            BoolSetting show = partPage.add(new BoolSetting("enabled", Setting.loc("settings.show"),
                    !java.util.Arrays.asList(hidden).contains(p)));
            show.sortPriority = -1;
            r.enabled.put(p, show);
            Choice c = choices.get(p);
            if (c != null) {
                r.choices.put(p, partPage.add(new ChoiceSetting(c.key, Setting.loc("settings." + c.key), c.options,
                        c.first)));
            }
        }
        readouts.put(BUFFERS + "." + key, r);
        return r.page;
    }

    @Override
    public List<String> shown(String buffer) {
        Readout r = readouts.get(BUFFERS + "." + buffer);
        if (r == null) {
            return null;
        }
        List<String> out = new ArrayList<String>();
        for (String p : r.order.order()) {
            if (r.enabled.get(p).get()) {
                out.add(p);
            }
        }
        return out;
    }

    /** The settings page of a group of readouts, made on first use. */
    public CategorySetting group(String group) {
        return root.category(group, Setting.loc("settings." + group));
    }

    /**
     * Declare a readout of group with these parts in their default speaking
     * order. Returns its page, where the module may add settings of its own
     * (an event's "announce").
     */
    public CategorySetting readout(String group, String key, List<String> parts) {
        return readout(group, key, parts, true);
    }

    /**
     * As {@link #readout(String, String, List)}; joined false for a readout
     * whose parts are sections of lines (a buffer), which take no suffix.
     */
    public CategorySetting readout(String group, String key, List<String> parts, boolean joined) {
        String id = group + "." + key;
        if (readouts.containsKey(id)) {
            throw new IllegalArgumentException("readout " + id + " declared twice");
        }
        Readout r = new Readout();
        r.page = group(group).add(new CategorySetting(key, Setting.loc(id)));
        r.order = PartOrder.attach(r.page, parts);
        for (String p : parts) {
            BoolSetting globalEnabled = (BoolSetting) part(p).child("enabled");
            CategorySetting partPage = r.page.add(new CategorySetting(p, Setting.loc("part." + p)));
            BoolSetting speak = partPage.add(BoolSetting.inheriting("enabled", Setting.loc("settings.speak"),
                    globalEnabled));
            speak.sortPriority = -1;
            r.enabled.put(p, speak);
            if (joined && !unsuffixed.contains(p)) {
                BoolSetting globalSuffix = (BoolSetting) part(p).child("include_suffix");
                r.includeSuffix.put(p, partPage.add(BoolSetting.inheriting("include_suffix",
                        Setting.loc("settings.include_suffix"), globalSuffix)));
            }
            Choice c = choices.get(p);
            if (c != null) {
                r.choices.put(p, partPage.add(ChoiceSetting.inheriting(c.key, Setting.loc("settings." + c.key),
                        (ChoiceSetting) part(p).child(c.key))));
            }
        }
        readouts.put(id, r);
        return r.page;
    }

    public boolean has(String id) {
        return readouts.containsKey(id);
    }

    /** What follows part's text in readout id (null for a node with none): a comma, or nothing. */
    public String suffixOf(String id, String part) {
        if (unsuffixed.contains(part)) {
            return "";
        }
        Readout r = id != null ? readouts.get(id) : null;
        BoolSetting s = r != null ? r.includeSuffix.get(part) : null;
        if (s == null) {
            CategorySetting g = (CategorySetting) global.child(part);
            s = g != null ? (BoolSetting) g.child("include_suffix") : null;
        }
        return s == null || s.get() ? SUFFIX : "";
    }

    /**
     * Declare an event: a readout of {@link #EVENTS} whose page also has
     * whether it is spoken and whether it is kept in the log buffer.
     */
    public CategorySetting event(String key, List<String> parts) {
        CategorySetting page = readout(EVENTS, key, parts);
        Readout r = readouts.get(EVENTS + "." + key);
        r.announce = page.add(new BoolSetting("announce", Setting.loc("settings.announce"), true));
        r.log = page.add(new BoolSetting("log", Setting.loc("settings.log"), true));
        return page;
    }

    /** A name is left out where the line before was of the same one; or it is always said. */
    public static final String NAMES_NEW = "new";
    public static final String NAMES_ALWAYS = "always";
    private ChoiceSetting names;

    private ChoiceSetting names() {
        if (names == null) {
            names = group(EVENTS).add(new ChoiceSetting("names", Setting.loc("settings.names"), java.util.Arrays.asList(
                    new ChoiceSetting.Option(NAMES_NEW, Setting.loc("wording.names_new")),
                    new ChoiceSetting.Option(NAMES_ALWAYS, Setting.loc("wording.names_always"))), NAMES_NEW));
            names.sortPriority = -1;
        }
        return names;
    }

    /** Whether event key leaves out a name just said. */
    public boolean dropsNames(String key) {
        Readout r = readout(EVENTS + "." + key);
        return r != null && r.names != null && NAMES_NEW.equals(r.names.get());
    }

    /**
     * As {@link #event(String, List)}, for one that befalls someone: its page
     * also has whether a name just said is said again, and whose the player
     * hears of.
     */
    public CategorySetting event(String key, List<String> parts, List<String> sides) {
        CategorySetting page = event(key, parts);
        Readout r = readouts.get(EVENTS + "." + key);
        r.names = page.add(ChoiceSetting.inheriting("names", Setting.loc("settings.names"), names()));
        for (String side : sides) {
            r.whose.put(side, page.add(new BoolSetting("of_" + side, Setting.loc("settings.of_" + side), true)));
        }
        return page;
    }

    /** Whether the player hears of event key for those of side; null for no one's, which is always heard. */
    public boolean hears(String key, String side) {
        Readout r = side == null ? null : readout(EVENTS + "." + key);
        BoolSetting s = r == null ? null : r.whose.get(side);
        return s == null || s.get();
    }

    /** Whether event key is spoken. */
    public boolean announces(String key) {
        Readout r = readout(EVENTS + "." + key);
        return r == null || r.announce == null || r.announce.get();
    }

    /** Whether event key is kept in the log buffer. */
    public boolean logs(String key) {
        Readout r = readout(EVENTS + "." + key);
        return r == null || r.log == null || r.log.get();
    }

    /** The parts of readout id in speaking order. */
    public List<String> parts(String id) {
        Readout r = readout(id);
        return r != null ? r.order.order() : new ArrayList<String>();
    }

    /** Whether part speaks in readout id. A part the readout does not declare follows its global setting. */
    public boolean speaks(String id, String part) {
        Readout r = readout(id);
        BoolSetting s = r != null ? r.enabled.get(part) : null;
        return s != null ? s.get() : globalSpeaks(part);
    }

    private boolean globalSpeaks(String part) {
        CategorySetting g = (CategorySetting) global.child(part);
        return g == null || ((BoolSetting) g.child("enabled")).get();
    }

    /**
     * The spoken line of readout id from its parts' texts (part key to text,
     * any order): the speaking parts with text, in the readout's order, each
     * followed by its suffix and a space before the next. Null when nothing
     * is left to say.
     */
    public String compose(String id, Map<String, String> texts) {
        StringBuilder sb = new StringBuilder();
        String pending = null;
        for (String p : parts(id)) {
            String t = texts.get(p);
            if (t == null || t.isEmpty() || !speaks(id, p)) {
                continue;
            }
            if (pending != null) {
                sb.append(joins(p) ? "" : pending).append(' ');
            }
            sb.append(t);
            pending = suffixOf(id, p);
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    /**
     * The lines of a sectioned readout (a buffer) from each part's lines
     * (part key to lines, any order): the speaking parts' lines, part by part
     * in the readout's order.
     */
    public List<String> lines(String id, Map<String, List<String>> sections) {
        List<String> out = new ArrayList<String>();
        for (String p : parts(id)) {
            List<String> section = sections.get(p);
            if (section != null && speaks(id, p)) {
                out.addAll(section);
            }
        }
        return out;
    }

    private Readout readout(String id) {
        Readout r = readouts.get(id);
        if (r == null && warned.add(id)) {
            WmLog.error("announcements: no readout " + id + " declared", null);
        }
        return r;
    }

    // ---- the navigator's view: a node's readout is a key in READOUTS; an
    // undeclared one is logged once and keeps its control type's order ----

    @Override
    public List<String> order(String readout) {
        Readout r = readout(id(readout));
        return r != null ? r.order.order() : null;
    }

    @Override
    public String suffix(String readout, String part) {
        String id = id(readout);
        return suffixOf(readout != null && readouts.containsKey(id) ? id : null, part);
    }

    @Override
    public boolean enabled(String readout, String part) {
        String id = id(readout);
        return readout != null && readouts.containsKey(id) ? speaks(id, part) : globalSpeaks(part);
    }
}
