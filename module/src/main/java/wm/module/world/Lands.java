package wm.module.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.components.TileBorderSegment;
import com.worldwalkergames.legacy.game.campaign.model.CampaignTime;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.model.Job;
import com.worldwalkergames.legacy.game.campaign.model.Objective;
import com.worldwalkergames.legacy.game.campaign.model.Order;
import com.worldwalkergames.legacy.game.campaign.model.Party;
import com.worldwalkergames.legacy.game.campaign.model.ResourceType;
import com.worldwalkergames.legacy.game.campaign.model.Site;
import com.worldwalkergames.legacy.game.campaign.model.Threat;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
import com.worldwalkergames.legacy.game.action.Action;
import com.worldwalkergames.legacy.game.model.DoomTrack;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.RememberedPlace;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.world.model.MapFeature;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;
import com.worldwalkergames.legacy.game.world.model.TileContents;

import wm.core.loc.Loc;
import wm.core.nav.Compass;
import wm.module.screens.Actors;
import wm.module.settings.Parts;

/** The overland map in words: its lands, the borders between them, and who is where. */
public final class Lands {
    private Lands() {
    }

    /** A land next to this one: where it lies, and the river or range to cross, if there is one. */
    public static final class Way {
        public final EID to;
        /** The river or range between, a thing of its own to stand on; null for a plain border. */
        public final EID border;
        private final OverlandTile.BorderType type;
        private final float dx;
        private final float dy;

        Way(EID to, EID border, OverlandTile.BorderType type, Vector2 from, Vector2 at) {
            this.to = to;
            this.border = border;
            this.type = type;
            this.dx = at.x - from.x;
            this.dy = at.y - from.y;
        }

        /** The next stop that way: the river or range if there is one, as the game's own controller takes it. */
        public EID next() {
            return border != null ? border : to;
        }

        /** Which of the eight ways, clockwise from north. */
        public int eighth() {
            return Compass.point(dx, dy, 8);
        }

        /** "south-southeast". */
        public String exactly() {
            return Loc.get("ui", "compass." + Compass.name(Compass.point(dx, dy, 16), 16));
        }

        /** "River, no bridge"; null over a plain border. */
        public String crossing() {
            return type == null || type == OverlandTile.BorderType.none ? null
                    : Loc.get("ui", "overland.border." + type.name());
        }
    }

    public static String eighthName(int eighth) {
        return Loc.get("ui", "compass." + Compass.name(eighth, 8));
    }

    /**
     * Every land next to this one, clockwise from north, by the line between
     * their centres: the way back is then always the opposite way. From a
     * river or range, the land on either side.
     */
    public static List<Way> ways(LegacyViewDependencies d, EID from) {
        List<Way> out = new ArrayList<Way>();
        TileBorderSegment segment = TileBorderSegment.byId(d.entities, from);
        if (segment != null) {
            OverlandTile a = segment.getTileA();
            OverlandTile b = segment.getTileB();
            if (a.inPlay) {
                out.add(new Way(a.id(), null, null, b.nodeLocation, a.nodeLocation));
            }
            if (b.inPlay) {
                out.add(new Way(b.id(), null, null, a.nodeLocation, b.nodeLocation));
            }
        }
        OverlandTile tile = segment != null ? null : OverlandTile.best(d.entities, from);
        for (int i = 0; tile != null && i < tile.edges.size; i++) {
            OverlandTile.Border edge = tile.edges.get(i);
            OverlandTile next = edge.neighbor == null || !edge.neighborInPlay || edge.neighborBiome == null ? null
                    : edge.getNeighbor(d.entities);
            if (next == null) {
                continue;
            }
            TileBorderSegment between = edge.isSelectable()
                    ? TileBorderSegment.find(d.entities, tile.id(), edge.neighbor) : null;
            out.add(new Way(next.id(), between == null ? null : between.id(), edge.borderType, tile.nodeLocation,
                    next.nodeLocation));
        }
        Collections.sort(out, new Comparator<Way>() {
            @Override
            public int compare(Way a, Way b) {
                return Double.compare(Compass.clockwise(a.dx, a.dy), Compass.clockwise(b.dx, b.dy));
            }
        });
        return out;
    }

    /** The ways on, "northeast, southeast 2, south". */
    public static String exits(LegacyViewDependencies d, EID from) {
        int[] count = new int[8];
        for (Way way : ways(d, from)) {
            count[way.eighth()]++;
        }
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < count.length; i++) {
            if (count[i] > 0) {
                out.add(count[i] == 1 ? eighthName(i)
                        : Loc.get("ui", "overland.exits_several", "way", eighthName(i), "n", count[i]));
            }
        }
        return out.isEmpty() ? null : Actors.join(out);
    }

    /** Each land next to this one, a line each: its name, where it lies, what is in the way. */
    public static List<String> neighbours(LegacyViewDependencies d, EID from) {
        List<String> out = new ArrayList<String>();
        for (Way way : ways(d, from)) {
            List<String> parts = new ArrayList<String>();
            parts.add(Units.name(d, d.entities.entity(way.to)));
            parts.add(way.exactly());
            parts.add(way.crossing());
            OverlandTile tile = OverlandTile.byId(d.entities, way.to);
            parts.add(tile.biome.passable ? null : Loc.get("ui", "overland.impassable"));
            while (parts.remove(null)) {
                continue;
            }
            out.add(Actors.join(parts));
        }
        return out;
    }

    /** "pine forest": the game's own word for the land. Null for a river or range. */
    public static String terrain(LegacyViewDependencies d, EID id) {
        OverlandTile tile = OverlandTile.byId(d.entities, id);
        return tile == null || tile.biome == null || tile.biome == OverlandTile.Biome.none ? null
                : Actors.clean(d.gameStrings.dynamic("biomeLong." + tile.biome.name()));
    }

    /** Which part of the lands now in play it lies in, "northeast of the region". */
    public static String part(LegacyViewDependencies d, EID id) {
        OverlandTile tile = OverlandTile.byId(d.entities, id);
        if (tile == null) {
            return null;
        }
        Rectangle all = null;
        Array<OverlandTile> tiles = OverlandTile.allInPlay(d.entities);
        for (int i = 0; i < tiles.size; i++) {
            Vector2 at = tiles.get(i).nodeLocation;
            if (all == null) {
                all = new Rectangle(at.x, at.y, 0, 0);
            } else {
                all.merge(at);
            }
        }
        if (all == null) {
            return null;
        }
        int x = third(tile.nodeLocation.x - all.x, all.width);
        int y = third(tile.nodeLocation.y - all.y, all.height);
        return x == 0 && y == 0 ? Loc.get("ui", "overland.middle")
                : Loc.get("ui", "overland.part", "way", eighthName(Compass.point(x, y, 8)));
    }

    private static int third(float at, float size) {
        return size <= 0 ? 0 : at < size / 3 ? -1 : at > size * 2 / 3 ? 1 : 0;
    }

    /**
     * Where it lies from here, "south-southeast, 2 lands away": the fewest
     * lands on foot, over open borders and through scouted land, as heroes go.
     */
    public static String whereabouts(LegacyViewDependencies d, EID from, EID to) {
        TileBorderSegment segment = TileBorderSegment.byId(d.entities, from);
        OverlandTile a = segment != null ? segment.getTileA() : OverlandTile.best(d.entities, from);
        OverlandTile b = OverlandTile.best(d.entities, to);
        if (a == null || b == null) {
            return null;
        }
        if (a == b) {
            return Loc.get("ui", "overland.here");
        }
        int steps = steps(d, a, b);
        return Actors.join(Arrays.asList(
                new Way(b.id(), null, null, a.nodeLocation, b.nodeLocation).exactly(),
                steps < 0 ? Loc.get("ui", "overland.no_way")
                        : Loc.get("ui", steps == 1 ? "overland.next" : "overland.away", "n", steps)));
    }

    private static int steps(LegacyViewDependencies d, OverlandTile from, OverlandTile to) {
        Map<OverlandTile, Integer> far = new HashMap<OverlandTile, Integer>();
        List<OverlandTile> queue = new ArrayList<OverlandTile>();
        far.put(from, 0);
        queue.add(from);
        for (int q = 0; q < queue.size(); q++) {
            OverlandTile at = queue.get(q);
            if (at == to) {
                return far.get(at);
            }
            if (at != from && !scouted(at)) {
                continue;
            }
            for (int i = 0; i < at.edges.size; i++) {
                OverlandTile next = at.edges.get(i).isPassable() ? at.edges.get(i).getNeighbor(d.entities) : null;
                if (next != null && !far.containsKey(next)) {
                    far.put(next, far.get(at) + 1);
                    queue.add(next);
                }
            }
        }
        return -1;
    }

    /** As the crow flies, between two lands or borders. */
    public static double distance(LegacyViewDependencies d, EID a, EID b) {
        Vector2 from = place(d, a);
        Vector2 to = place(d, b);
        return from == null || to == null ? Double.MAX_VALUE : from.dst(to);
    }

    private static Vector2 place(LegacyViewDependencies d, EID id) {
        TileBorderSegment segment = TileBorderSegment.byId(d.entities, id);
        OverlandTile tile = segment != null ? null : OverlandTile.byId(d.entities, id);
        return segment != null ? segment.getNavPoint() : tile == null ? null : tile.nodeLocation;
    }

    /** What makes a land worth a visit; one may be listed under several. */
    public enum Interest {
        goals, events, threats, incursions, sites, work, jobs, unscouted, heroes, players
    }

    public static boolean of(LegacyViewDependencies d, Interest why, OverlandTile tile, Map<EID, String> goals) {
        if (why == Interest.goals) {
            return goals.containsKey(tile.id());
        }
        if (why == Interest.players) {
            return !Company.watching(d, tile.id()).isEmpty();
        }
        if (!tile.biome.passable) {
            return false;
        }
        switch (why) {
            case events:
                for (Entity action : actions(d, tile)) {
                    if (action.contains(Event.class)) {
                        return true;
                    }
                }
                return false;
            case work:
                for (Entity action : actions(d, tile)) {
                    if (action.contains(Job.class) && begun(Job.of(action))) {
                        return true;
                    }
                }
                return false;
            case jobs:
                for (Entity action : actions(d, tile)) {
                    if (action.contains(Job.class) && !begun(Job.of(action))) {
                        return true;
                    }
                }
                return !Banners.of(d, tile).isEmpty();
            case threats:
                return tile.countContents(Threat.class) > 0;
            case sites:
                return scouted(tile) && tile.countContents(Site.class) > 0;
            case unscouted:
                return !scouted(tile);
            default:
                return tile.countContents(Hero.class) > 0;
        }
    }

    /** Which page of the settings words it, by {@link Parts}. */
    public static String kind(LegacyViewDependencies d, EID id) {
        OverlandTile tile = OverlandTile.byId(d.entities, id);
        return TileBorderSegment.byId(d.entities, id) != null ? Parts.BORDER
                : tile != null && tile.biome.passable && !scouted(tile) ? Parts.UNSCOUTED : Parts.LAND;
    }

    static boolean scouted(OverlandTile tile) {
        return tile.getVisibilityState(null) == TileContents.TileVisibility.visible;
    }

    /** What the game's goals point out on its map: the land, and the names of the goals there. */
    public static Map<EID, String> goals(LegacyViewDependencies d) {
        Map<EID, Set<String>> found = new HashMap<EID, Set<String>>();
        for (Objective goal : Objective.all(d.entities)) {
            if (goal.type != GameType.CAMPAIGN || !(goal.visible || goal.feedbackVisibleAnyway)) {
                continue;
            }
            for (int i = 0; i < goal.feedback.size; i++) {
                Objective.Feedback mark = goal.feedback.get(i);
                Array<Action.ActionTarget> targets = mark.overland == null ? null : goal.targets.getAll(mark.role);
                for (int t = 0; targets != null && t < targets.size; t++) {
                    OverlandTile at = targets.get(t).bestTile(d.entities);
                    if (at != null) {
                        Set<String> there = found.get(at.id());
                        if (there == null) {
                            there = new LinkedHashSet<String>();
                            found.put(at.id(), there);
                        }
                        there.add(Actors.clean(d.gameStrings.objectiveName(d.entities, goal)));
                    }
                }
            }
        }
        Map<EID, String> out = new HashMap<EID, String>();
        for (Map.Entry<EID, Set<String>> land : found.entrySet()) {
            out.put(land.getKey(), Actors.join(new ArrayList<String>(land.getValue())));
        }
        return out;
    }

    /** The land's name, what is known of it, its sites, foes and heroes, all in one: what a word is looked for in. */
    public static String line(LegacyViewDependencies d, EID id) {
        return Actors.join(new ArrayList<String>(facts(d, id).values()));
    }

    /** What is so of a land, or of a border between two, by {@link Parts}, in their default order. */
    public static Map<String, String> facts(LegacyViewDependencies d, EID id) {
        Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        Entity e = d.entities.entity(id);
        if (e == null) {
            return out;
        }
        GameStrings strings = d.gameStrings;
        put(out, Parts.LABEL, Units.name(d, e));
        OverlandTile tile = OverlandTile.any(e);
        String goal = tile == null ? null : goals(d).get(tile.id());
        put(out, Parts.GOALS, goal == null ? null : Loc.get("ui", "event.goal", "goal", goal));
        if (tile != null && tile.biome.passable) {
            List<String> state = new ArrayList<String>();
            switch (tile.condition) {
                case flooded:
                    state.add(Actors.clean(strings.ui("entityTip.floodedTile")));
                    break;
                case onFire:
                    state.add(Actors.clean(strings.ui("entityTip.onFireTile")));
                    break;
                case desolate:
                    state.add(Actors.clean(strings.ui("entityTip.desolateTile")));
                    break;
                default:
            }
            List<String> sites = new ArrayList<String>();
            if (!scouted(tile)) {
                state.add(Loc.get("ui", "overland.unscouted"));
            } else {
                sites(d, tile, sites);
            }
            put(out, Parts.LAND_STATE, state);
            put(out, Parts.SITES, sites);
            put(out, Parts.LANDMARKS, scouted(tile) ? landmarks(d, tile) : new ArrayList<String>());
            put(out, Parts.PROVIDES, scouted(tile) ? provides(d, tile) : new ArrayList<String>());
            List<String> foes = new ArrayList<String>();
            Array<Threat> threats = tile.filterContents(Threat.class);
            for (int i = 0; i < threats.size; i++) {
                if (threats.get(i).inhabitingSite == null || !scouted(tile)) {
                    foes.add(foe(d, threats.get(i)));
                }
            }
            if (Status.of(tile).hasAnyAspect("infestedTile")) {
                foes.add(Loc.get("ui", "overland.infested"));
                foes.add(ambush(tile) ? Loc.get("ui", "overland.ambush") : null);
            }
            put(out, Parts.THREATS, foes);
            List<String> armies = new ArrayList<String>();
            incursions(d, tile, armies);
            put(out, Parts.INCURSION, armies);
            AspectInstance defense = Status.of(tile).getAspectInstance("overlandPreparedDefense");
            if (defense != null && defense.value > 0) {
                put(out, Parts.DEFENSE, Loc.get("ui", "overland.defense", "n", (int) defense.value));
            }
            List<String> here = new ArrayList<String>();
            Array<Hero> heroes = tile.filterContents(Hero.class);
            for (int i = 0; i < heroes.size; i++) {
                here.add(Actors.clean(strings.shortName(d.entities, heroes.get(i).entity())));
            }
            here.addAll(bound(d, tile));
            put(out, Parts.HEROES, here);
        }
        List<String> work = new ArrayList<String>();
        actions(d, Status.any(e), work);
        put(out, Parts.WORK, work);
        put(out, Parts.PROGRESS, tile == null ? new ArrayList<String>() : progress(d, tile));
        List<String> jobs = tile == null || !tile.biome.passable ? new ArrayList<String>() : Banners.of(d, tile);
        put(out, Parts.JOBS, jobs.isEmpty() ? null : Loc.get("ui", "overland.jobs", "jobs", Actors.join(jobs)));
        List<String> players = Company.watching(d, id);
        put(out, Parts.WATCHED, players.isEmpty() ? null
                : Loc.get("ui", "overland.watched", "names", Actors.join(players)));
        return out;
    }

    private static void put(Map<String, String> out, String part, String text) {
        if (text != null && !text.isEmpty()) {
            out.put(part, text);
        }
    }

    private static void put(Map<String, String> out, String part, List<String> texts) {
        while (texts.remove(null)) {
            continue;
        }
        if (!texts.isEmpty()) {
            out.put(part, Actors.join(texts));
        }
    }

    // ---- incursions: armies on the march, their route drawn on the game's map ----

    private static List<Threat> incursions(LegacyViewDependencies d) {
        List<Threat> out = new ArrayList<Threat>();
        for (Threat threat : Threat.all(d.entities)) {
            if (threat.getIncursionSize() > 0 && OverlandTile.best(d.entities, threat.id()) != null) {
                out.add(threat);
            }
        }
        return out;
    }

    // The lands still ahead of it, the next one first; it plans again at each stop.
    private static List<EID> ahead(LegacyViewDependencies d, Threat threat) {
        List<EID> out = new ArrayList<EID>();
        EID at = OverlandTile.best(d.entities, threat.id()).id();
        for (int i = 0; threat.path != null && i < threat.path.size; i++) {
            EID next = threat.path.getItemAt(i);
            if (!next.equals(at)) {
                out.add(next);
            }
        }
        return out;
    }

    /** Where each incursion is, then the lands on its route, in the order it comes to them. */
    public static List<EID> incursionRoutes(LegacyViewDependencies d) {
        List<EID> out = new ArrayList<EID>();
        for (Threat threat : incursions(d)) {
            out.add(OverlandTile.best(d.entities, threat.id()).id());
            out.addAll(ahead(d, threat));
        }
        return out;
    }

    // Whether this incursion is on its way to the land now, not only later on its route.
    private static AspectInstance coming(OverlandTile tile, Threat threat) {
        Array<AspectInstance> notices = Status.of(tile).getAllMatchingAspects("incursionMovingHere");
        for (int i = 0; i < notices.size; i++) {
            if (threat.id().equals(notices.get(i).aspect.parameters.get(1).id)) {
                return notices.get(i);
            }
        }
        return null;
    }

    /** How near an incursion is to a land, the nearest first. */
    enum March {
        here("overland.incursion_here"), next("overland.incursion"), later("overland.incursion_route"), none(null);

        private final String key;

        March(String key) {
            this.key = key;
        }
    }

    private static March march(LegacyViewDependencies d, OverlandTile tile, Threat threat) {
        return OverlandTile.best(d.entities, threat.id()) == tile ? March.here
                : coming(tile, threat) != null ? March.next
                : ahead(d, threat).contains(tile.id()) ? March.later : March.none;
    }

    /** The nearest of them all. */
    static March march(LegacyViewDependencies d, OverlandTile tile) {
        March nearest = March.none;
        for (Threat threat : incursions(d)) {
            March one = march(d, tile, threat);
            nearest = one.compareTo(nearest) < 0 ? one : nearest;
        }
        return nearest;
    }

    private static void incursions(LegacyViewDependencies d, OverlandTile tile, List<String> parts) {
        for (Threat threat : incursions(d)) {
            March march = march(d, tile, threat);
            if (march != March.none) {
                parts.add(Loc.get("ui", march.key, "n", threat.getIncursionSize()));
            }
        }
    }

    /** "arrives in 5 days", for the land an incursion comes to next; null for any other. */
    public static String arrival(LegacyViewDependencies d, EID id) {
        OverlandTile tile = OverlandTile.byId(d.entities, id);
        List<String> out = new ArrayList<String>();
        for (Threat threat : tile == null ? new ArrayList<Threat>() : incursions(d)) {
            AspectInstance notice = coming(tile, threat);
            if (notice != null) {
                long span = (long) (notice.aspect.parameters.get(2).number - (float) CampaignTime.in(d.entities).now);
                out.add(Loc.get("ui", "overland.incursion_arrives", "days",
                        Actors.clean(d.gameStrings.timeSpanDays(Math.max(0, span)))));
            }
        }
        return out.isEmpty() ? null : Actors.join(out);
    }

    // For the land an incursion is on: "Raging Gorgons, route: Rowan Plains, Knightwild".
    private static void routes(LegacyViewDependencies d, EID id, List<String> out) {
        for (Threat threat : incursions(d)) {
            List<String> names = new ArrayList<String>();
            for (EID next : ahead(d, threat)) {
                names.add(Units.name(d, d.entities.entity(next)));
            }
            if (!names.isEmpty() && OverlandTile.best(d.entities, threat.id()).id().equals(id)) {
                out.add(Loc.get("ui", "overland.incursion_path", "who", Units.name(d, threat.entity()), "lands",
                        Actors.join(names)));
            }
        }
    }

    // One or two heroes on an infested land: the game draws an eye over them.
    private static boolean ambush(OverlandTile tile) {
        int here = 0;
        Array<Hero> heroes = tile.filterContents(Hero.class);
        for (int i = 0; i < heroes.size; i++) {
            here += heroes.get(i).aliveAndActive() ? 1 : 0;
        }
        return here > 0 && here < 3;
    }

    private static String foe(LegacyViewDependencies d, Threat threat) {
        return Loc.get("ui", "overland.strength", "who", Units.name(d, threat.entity()), "n", strength(d, threat));
    }

    // As the game's tooltip of a threat counts it: with the lands it infests, and the calamities still to be drawn.
    private static int strength(LegacyViewDependencies d, Threat threat) {
        int out = threat.getStrength(true);
        DoomTrack track = DoomTrack.any(d.entities);
        if (track != null && threat.useExtraChapterCards
                && (threat.specificTracks == null || threat.specificTracks.isEmpty())) {
            out += track.numExtraCardsToDraw(threat.flavor);
        }
        return out;
    }

    private static void sites(LegacyViewDependencies d, OverlandTile tile, List<String> parts) {
        Array<Site> sites = tile.filterContents(Site.class);
        for (int i = 0; i < sites.size; i++) {
            Site site = sites.get(i);
            String name = Units.name(d, site.entity());
            if (!parts.contains(name)) {
                parts.add(name);
            }
            Threat threat = site.lurkingThreat == null ? null : Threat.byId(d.entities, site.lurkingThreat);
            if (threat != null) {
                // "Occupied by Raging Gorgons." ends in a stop of its own.
                parts.add(Loc.get("ui", "overland.strength", "who", Actors.clean(d.gameStrings.ui(
                        "characterTip.occupiedSite", d.gameStrings.bestName(d.entities, threat))).replaceAll("\\.$", ""),
                        "n", strength(d, threat)));
            }
            actions(d, Status.any(site.entity()), parts);
        }
    }

    // The icons the game draws under a site: "provides 1 Ingot if developed". Each by its name where there are several.
    private static List<String> provides(LegacyViewDependencies d, OverlandTile tile) {
        Array<Site> sites = tile.filterContents(Site.class);
        List<String> out = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < sites.size; i++) {
            Status status = Status.any(sites.get(i).entity());
            String what = status == null || status.hasAspect("destroyedTown") ? null : resources(d, status);
            if (what == null) {
                continue;
            }
            boolean held = sites.get(i).lurkingThreat != null;
            boolean works = status.hasAspect("workingStation");
            out.add(Loc.get("ui", barren(tile) ? "overland.provides_nothing"
                    : works ? held ? "overland.provides_retaken" : "overland.provides"
                            : held ? "overland.provides_captured" : "overland.provides_developed", "what", what));
            names.add(Units.name(d, sites.get(i).entity()));
        }
        for (Entity place : remembered(d, tile)) {
            Status status = Status.any(place);
            String what = status == null ? null : resources(d, status);
            if (what != null) {
                out.add(Loc.get("ui", barren(tile) ? "overland.provides_nothing" : "overland.provides", "what", what));
                names.add(landmark(place));
            }
        }
        for (int i = 0; out.size() > 1 && i < out.size(); i++) {
            if (names.get(i) != null) {
                out.set(i, Loc.get("ui", "overland.site", "name", names.get(i), "what", out.get(i)));
            }
        }
        return out;
    }

    private static boolean barren(OverlandTile tile) {
        return tile.condition == OverlandTile.Condition.flooded || tile.condition == OverlandTile.Condition.desolate;
    }

    // ---- what events left behind, "eagle on a crag": a picture the game has no name for ----

    private static List<Entity> remembered(LegacyViewDependencies d, OverlandTile tile) {
        List<Entity> out = new ArrayList<Entity>();
        Array<EID> contents = tile.contents();
        for (int i = 0; i < contents.size; i++) {
            Entity e = d.entities.entity(contents.get(i));
            if (e != null && e.contains(RememberedPlace.class) && MapFeature.any(e) != null) {
                out.add(e);
            }
        }
        return out;
    }

    private static List<String> landmarks(LegacyViewDependencies d, OverlandTile tile) {
        List<String> out = new ArrayList<String>();
        for (Entity place : remembered(d, tile)) {
            out.add(landmark(place));
        }
        return out;
    }

    private static final Set<String> unnamed = new java.util.HashSet<String>();

    private static String landmark(Entity place) {
        MapFeature picture = MapFeature.any(place);
        String id = picture.info == null ? "" : picture.info.id;
        String key = id.replace("remembered_", "remembered.");
        String name = Loc.getOrDefault("ui", key, "");
        if (!name.isEmpty()) {
            return name;
        }
        if (unnamed.add(id)) { // a mod's, or an update's
            wm.contracts.WmLog.error("no words for the remembered place " + id, null);
        }
        return Loc.get("ui", "overland.landmark");
    }

    // "2 Hides, 1 Ingot"; null for none.
    private static String resources(LegacyViewDependencies d, Status status) {
        List<String> out = new ArrayList<String>();
        for (AspectInstance a : status.aspects.values()) {
            ResourceType type = a.aspect.id.startsWith("stationProvides")
                    ? ResourceType.lookupByProvidesAspect(a.aspect.id) : null;
            if (type != null && a.value >= 1) {
                out.add(amount(d, type, (int) a.value));
            }
        }
        return out.isEmpty() ? null : Actors.join(out);
    }

    /** "3 Hides". */
    public static String amount(LegacyViewDependencies d, ResourceType type, int n) {
        return n + " " + Actors.clean(d.gameStrings.dynamic(n == 1 ? type.singularKey : type.pluralKey));
    }

    // The work under way and the events waiting on a land or site.
    private static void actions(LegacyViewDependencies d, Status status, List<String> parts) {
        for (int i = 0; status != null && i < status.activeActions.size; i++) {
            Entity action = d.entities.entity(status.activeActions.get(i));
            if (action != null && (action.contains(Event.class) || action.contains(Job.class))) {
                Job job = Job.any(action);
                parts.add(job != null && job.jobState != Job.JobState.valid && job.laborProgress > 0
                        ? Loc.get("ui", "overland.stalled", "what", Units.name(d, action)) : Units.name(d, action));
            }
        }
    }

    // Those of the land itself, and of its sites where they are known.
    private static List<Entity> actions(LegacyViewDependencies d, OverlandTile tile) {
        List<Status> on = new ArrayList<Status>();
        on.add(Status.any(tile));
        Array<Site> sites = tile.biome.passable && scouted(tile) ? tile.filterContents(Site.class) : new Array<Site>();
        for (int i = 0; i < sites.size; i++) {
            on.add(Status.any(sites.get(i).entity()));
        }
        List<Entity> out = new ArrayList<Entity>();
        for (Status status : on) {
            for (int i = 0; status != null && i < status.activeActions.size; i++) {
                Entity action = d.entities.entity(status.activeActions.get(i));
                if (action != null) {
                    out.add(action);
                }
            }
        }
        return out;
    }

    // Not one that only waits for someone to take it.
    private static boolean begun(Job job) {
        return job.jobState == Job.JobState.valid || job.laborProgress > 0;
    }

    // How full the banner of each job here is: "40 percent done, 5 days left".
    private static List<String> progress(LegacyViewDependencies d, OverlandTile tile) {
        List<String> out = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        for (Entity action : actions(d, tile)) {
            Job job = Job.any(action);
            if (job == null || job.effect == null || job.effect.labor() == null || !begun(job)) {
                continue;
            }
            float done = job.overallProgress(new com.worldwalkergames.legacy.game.action.IReadOnlyRoleMap.LookupHost(
                    d.entities, job.choices));
            String how = job.laborProgress <= 0 ? Loc.get("ui", "overland.not_begun")
                    : Loc.get("ui", "overland.done", "n", (int) (100 * done));
            int days = daysLeft(d, job);
            out.add(days <= 0 ? how : Actors.join(Arrays.asList(how,
                    Loc.get("ui", days == 1 ? "overland.day_left" : "overland.days_left", "n", days))));
            names.add(Units.name(d, action));
        }
        for (int i = 0; out.size() > 1 && i < out.size(); i++) {
            out.set(i, Loc.get("ui", "overland.site", "name", names.get(i), "what", out.get(i)));
        }
        return out;
    }

    /** The game's tooltip for it, then the lands around it and its part of the region, by {@link Parts}. */
    public static Map<String, List<String>> sections(LegacyViewDependencies d, EID id) {
        Entity e = d.entities.entity(id);
        if (e == null) {
            return new HashMap<String, List<String>>();
        }
        Map<String, List<String>> out = Units.sections(d, e, EntityTooltip.Mode.overland);
        List<String> routes = new ArrayList<String>();
        routes(d, id, routes);
        out.put(Parts.ROUTES, routes);
        out.put(Parts.NEIGHBOURS, neighbours(d, id));
        String part = part(d, id);
        out.put(Parts.REGION, part == null ? new ArrayList<String>() : java.util.Arrays.asList(part));
        String exits = exits(d, id);
        out.put(Parts.EXITS, exits == null ? new ArrayList<String>() : java.util.Arrays.asList(exits));
        return out;
    }

    // The job a hero works at: the game marks it on the hero; one led as a party is on the party.
    private static Job job(LegacyViewDependencies d, Entity hero) {
        EID assigned = com.worldwalkergames.legacy.game.campaign.model.JobResource.assignment(hero);
        Job job = assigned == null ? null : Job.any(d.entities, assigned);
        if (job == null) {
            Party party = Party.findPartyForMember(d.entities, hero.id);
            job = party == null || party.jobId == null ? null : Job.byId(d.entities, party.jobId);
        }
        return job;
    }

    /**
     * Days of work left, as the game advances a job each day: the labor still
     * owed over the speed of those at work on its land, the best at full pace
     * and each helper at the job's helper rate. -1 where nobody is there yet.
     */
    private static int daysLeft(LegacyViewDependencies d, Job job) {
        com.worldwalkergames.legacy.game.model.effect.Labor labor = job.effect == null ? null : job.effect.labor();
        if (labor == null || job.jobState != Job.JobState.valid) {
            return -1;
        }
        float remaining = job.remainingTime(
                new com.worldwalkergames.legacy.game.action.IReadOnlyRoleMap.LookupHost(d.entities, job.choices));
        Array<com.worldwalkergames.legacy.game.action.Action.ActionTarget> all = job.choices.getAll(labor.role);
        OverlandTile tile = job.getTile(d.entities);
        float sum = 0;
        float best = Float.NEGATIVE_INFINITY;
        for (int i = 0; all != null && i < all.size; i++) {
            Entity worker = d.entities.entity(all.get(i).entityId);
            if (worker != null && (!labor.mustBeLocalToParticipate || OverlandTile.best(d.entities, worker) == tile)) {
                float speed = labor.calculateSpeed(worker);
                sum += speed;
                best = Math.max(best, speed);
            }
        }
        if (sum <= 0) {
            return -1;
        }
        return (int) Math.ceil(remaining / (best + labor.helperContributionSpeed * (sum - best)));
    }

    /** A hero on the map: name, class, vitals, what they are about, where; worded as readout id has it. */
    public static Map<String, String> hero(LegacyViewDependencies d, Entity hero, String id) {
        Map<String, String> out = who(d, hero, id);
        Job job = job(d, hero);
        if (job != null) {
            String task = Actors.clean(d.gameStrings.getJobCurrentTask(d.entities, job.effect, job.choices));
            put(out, Parts.TASK, task != null ? task : Actors.clean(d.gameStrings.abilityName(job.effect)));
            String to = bound(d, hero.id);
            put(out, Parts.DESTINATION, to == null ? null : Loc.get("ui", "overland.bound", "land", to));
            int days = daysLeft(d, job);
            if (days > 0) {
                put(out, Parts.DAYS_LEFT, Loc.get("ui", days == 1 ? "overland.day_left" : "overland.days_left", "n", days));
            }
        } else {
            // As the game's own card has it: a party's orders, else idle.
            Party party = Party.findPartyForMember(d.entities, hero.id);
            put(out, Parts.TASK, party != null && party.orders.size > 0
                    ? order(d, party, hero.id)
                    : Actors.clean(d.gameStrings.ui("currentActivity.idleHero")));
        }
        OverlandTile at = OverlandTile.best(d.entities, hero);
        if (at != null) {
            put(out, Parts.PLACE, Units.name(d, at.entity()));
        }
        Units.player(d, hero, out);
        return out;
    }

    // ---- who is going where: the game draws the way, and a flag where it ends ----

    // The lands a hero has yet to come to, the last where they are bound; empty for one who is there or stays.
    private static List<EID> way(LegacyViewDependencies d, EID hero) {
        List<EID> out = new ArrayList<EID>();
        Party party = Party.findPartyForMember(d.entities, hero);
        for (int i = 0; party != null && i < party.groups.size; i++) {
            Party.TravelGroup group = party.groups.get(i);
            for (int n = 0; group.members.contains(hero, false) && n < group.path.size; n++) {
                EID land = group.path.getItemAt(n);
                if (!land.equals(group.currentTile)) {
                    out.add(land);
                }
            }
        }
        return out;
    }

    private static String bound(LegacyViewDependencies d, EID hero) {
        List<EID> way = way(d, hero);
        return way.isEmpty() ? null : Units.name(d, d.entities.entity(way.get(way.size() - 1)));
    }

    // "Aym, Worla on the way here"
    private static List<String> bound(LegacyViewDependencies d, OverlandTile tile) {
        List<String> names = new ArrayList<String>();
        for (Hero hero : Hero.allInPlay(d.entities)) {
            List<EID> way = way(d, hero.id());
            if (!way.isEmpty() && way.get(way.size() - 1).equals(tile.id())) {
                names.add(Actors.clean(d.gameStrings.shortName(d.entities, hero.entity())));
            }
        }
        return names.isEmpty() ? names : Arrays.asList(Loc.get("ui", "overland.bound_here", "names", Actors.join(names)));
    }

    // "Travel to Rowan Plains", where the game has only "Travel to destination".
    private static String order(LegacyViewDependencies d, Party party, EID hero) {
        Order order = party.orders.getItemAt(0);
        String to = order.type == Order.Type.travel ? bound(d, hero) : null;
        return Actors.clean(to == null ? d.gameStrings.orderSummary(d.entities, order)
                : d.gameStrings.ui("orderSummaryTravelTo", to));
    }

    /** "route: Rowan Plains, Knightwild", for a hero or the members of a party on their way. */
    public static List<String> route(LegacyViewDependencies d, Iterable<EID> heroes) {
        List<String> out = new ArrayList<String>();
        for (EID hero : heroes) {
            List<String> names = new ArrayList<String>();
            for (EID land : way(d, hero)) {
                names.add(Units.name(d, d.entities.entity(land)));
            }
            String line = names.isEmpty() ? null
                    : Loc.get("ui", "overland.route", "lands", Actors.join(names));
            if (line != null && !out.contains(line)) {
                out.add(line);
            }
        }
        return out;
    }

    /** Two or more on the way together, whom the map takes as one: "Party of Aym, Worla", their orders, where. */
    public static Map<String, String> party(LegacyViewDependencies d, Party party) {
        Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        List<String> names = new ArrayList<String>();
        List<String> places = new ArrayList<String>();
        for (Hero hero : Hero.allInPlay(d.entities)) {
            if (party.members.contains(hero.id())) {
                names.add(Actors.clean(d.gameStrings.shortName(d.entities, hero.entity())));
                OverlandTile at = OverlandTile.best(d.entities, hero.entity());
                String place = at == null ? null : Units.name(d, at.entity());
                if (place != null && !places.contains(place)) {
                    places.add(place);
                }
            }
        }
        put(out, Parts.LABEL, Loc.get("ui", "overland.party", "names", Actors.join(names)));
        if (party.orders.size > 0) {
            put(out, Parts.TASK, order(d, party, party.members.iterator().next()));
        }
        put(out, Parts.PLACE, places);
        return out;
    }

    /** Name, class and vitals alone, as the Omenroad's page has its heroes. */
    public static Map<String, String> who(LegacyViewDependencies d, Entity hero, String id) {
        Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        Status status = Status.of(hero);
        put(out, Parts.LABEL, Units.name(d, hero));
        put(out, Parts.OCCUPATION, Actors.clean(d.gameStrings.occupation(status, false, 0)));
        Units.vitals(d, status, id, out);
        return out;
    }
}
