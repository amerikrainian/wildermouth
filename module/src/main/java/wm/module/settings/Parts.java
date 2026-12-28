package wm.module.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import wm.core.graph.AnnouncementKinds;
import wm.core.settings.Announcements;
import wm.core.settings.ChoiceSetting;
import wm.core.settings.Setting;

/**
 * The facts the mod tells of the game's things, by name, and the readouts and
 * buffer pages made of them, in their default order. One name per fact, so
 * what is silenced for all is silenced wherever it is said.
 */
public final class Parts {
    private Parts() {
    }

    public static final String LABEL = AnnouncementKinds.LABEL;

    // ---- a unit ----
    public static final String SIZE = "size";
    public static final String HEALTH = "health";
    public static final String ARMOR = "armor";
    public static final String WARDING = "warding";
    public static final String CONDITIONS = "conditions";
    /** Beside an ally, the two shielding each other. */
    public static final String WALLING = "walling";
    public static final String ACTIONS = "actions";
    /** The free action of the turn, while it is left. */
    public static final String SWIFT = "swift";
    /** What they are to the hero in hand: friend, rival, lover. */
    public static final String RELATION = "relation";
    /** Whose it is, with several at the table. */
    public static final String PLAYER = "player";
    /** The door or scenery a unit stands on. */
    public static final String BENEATH = "beneath";

    // ---- a tile ----
    public static final String COVER = "cover";
    public static final String HAZARD = "hazard";
    public static final String INTERFUSED = "interfused";
    public static final String GROUND = "ground";
    public static final String ESCAPE = "escape";
    public static final String ZONES = "zones";
    public static final String GOALS = "goals";
    public static final String TURNS_LEFT = "turns_left";
    public static final String SIGHT = "sight";
    /** What moving there costs, or that what is aimed can be used there. */
    public static final String AIM = "aim";
    public static final String FORECAST = "forecast";
    /** Whom the hero in hand would flank from there, and whom else they could attack. */
    public static final String FLANK = "flank";
    public static final String REACH = "reach";
    /** Whom they would wall with there, and with whom no more. */
    public static final String WALLING_CHANGE = "walling_change";
    public static final String COORDS = "coords";

    // ---- a land, a hero on the map, a stop of the Omenroad ----
    public static final String CROSSING = "crossing";
    public static final String LAND_STATE = "land_state";
    public static final String SITES = "sites";
    /** The pictures events left on the map. */
    public static final String LANDMARKS = "landmarks";
    /** What its sites bring in at the chapter's end, or would. */
    public static final String PROVIDES = "provides";
    public static final String THREATS = "threats";
    public static final String INCURSION = "incursion";
    public static final String DEFENSE = "defense";
    public static final String HEROES = "heroes";
    public static final String WORK = "work";
    /** How far the work is, and the days it will take yet: not said again as time runs. */
    public static final String PROGRESS = "progress";
    /** What could be begun there, as banners on the map show. */
    public static final String JOBS = "jobs";
    /** Which other players have it selected or point at it. */
    public static final String WATCHED = "watched";
    public static final String ARRIVAL = "arrival";
    public static final String WAY = "way";
    public static final String TERRAIN = "terrain";
    public static final String EXITS = "exits";
    public static final String OCCUPATION = "occupation";
    public static final String TASK = "task";
    /** Where one with work to do is still going. */
    public static final String DESTINATION = "destination";
    public static final String DAYS_LEFT = "days_left";
    public static final String PLACE = "place";
    public static final String MARKED = "marked";
    public static final String STOP_STATE = "stop_state";
    public static final String LEADS_TO = "leads_to";
    public static final String GIVES_UP = "gives_up";

    // ---- an ability ----
    public static final String STATS = "stats";
    public static final String SOURCE = "source";
    /** How often it can still be used, and in how many turns it can be again. */
    public static final String USES = "uses";
    public static final String COOLDOWN = "cooldown";

    // ---- the control buffer's own: lines of the game's tooltips and the mod's ----
    /** The corners of a big unit. */
    public static final String EXTENT = "extent";
    public static final String VITALS = "vitals";
    public static final String SUMMARY = "summary";
    public static final String ABILITIES = "abilities";
    public static final String EXPLAINED = "explained";
    public static final String INTERFUSIONS = "interfusions";
    /** What the words in the other lines mean. */
    public static final String MEANINGS = "meanings";
    public static final String GROUND_EXPLAINED = "ground_explained";
    public static final String ROUTES = "routes";
    public static final String NEIGHBOURS = "neighbours";
    public static final String REGION = "region";

    // ---- what the keys tell ----
    public static final String WHAT = "what";

    public static final String LAND = "land";
    public static final String UNSCOUTED = "unscouted";
    /** A river or mountain range, bridged or not. */
    public static final String BORDER = "border";
    public static final String MAP_HERO = "map_hero";
    public static final String STOP = "stop";
    public static final String ABILITY = "ability";

    /** A point of interest heard from where the player is. */
    public static final String AFAR = Announcements.GLANCES + ".afar";
    /** S on the board. */
    public static final String AROUND = Announcements.GLANCES + ".around";
    /** H: how whoever the cursor is on stands; D: what hinders and helps them. With Ctrl, whoever the scanner is on. */
    public static final String GLANCE_VITALS = Announcements.GLANCES + ".vitals";
    public static final String GLANCE_CONDITIONS = Announcements.GLANCES + ".conditions";
    /** A: what the hero in hand can still do; with Shift, each of the heroes. */
    public static final String GLANCE_ACTIONS = Announcements.GLANCES + ".actions";
    /** V and B: the foes in sight and the heroes, the nearest first. */
    public static final String GLANCE_ENEMIES = Announcements.GLANCES + ".enemies";
    public static final String GLANCE_HEROES = Announcements.GLANCES + ".heroes";
    /** What is worked out only once the cursor has come. */
    public static final List<String> FORESEEN = Arrays.asList(FORECAST, FLANK, REACH, WALLING_CHANGE);
    public static final String[] SIDES = {"north", "east", "south", "west"};

    /** The ways a number can be said, and the default first. */
    public static final String FULL = "full";
    public static final String SHORT = "short";
    public static final String NUMBER = "number";
    public static final String HARMFUL = "harmful";
    public static final String COUNT = "count";
    public static final String CHANCE = "chance";
    public static final String NAMES = "names";

    /** The setting that says how much of its neighbours S tells. */
    static final String DETAIL = "detail";

    private static final String WORDING = "wording";

    private static final List<String> ON_TILE = Arrays.asList(HAZARD, INTERFUSED, GROUND, ESCAPE, ZONES, GOALS,
            TURNS_LEFT);
    private static final List<String> LAST = Arrays.asList(AIM, FORECAST, FLANK, REACH, WALLING_CHANGE,
            COORDS);
    private static final List<String> VITAL = Arrays.asList(HEALTH, ARMOR, WARDING);

    static void declare(Announcements a) {
        a.runsOn(SIZE);
        for (String number : VITAL) {
            a.choice(number, WORDING, options(FULL, SHORT, NUMBER));
        }
        a.choice(CONDITIONS, WORDING, options(FULL, HARMFUL, COUNT));
        a.choice(FORECAST, WORDING, options(FULL, CHANCE));
        a.choice(REACH, WORDING, options(FULL, COUNT));

        List<String> unit = join(Arrays.asList(LABEL, SIZE), VITAL, Arrays.asList(CONDITIONS, WALLING));
        List<String> after = join(Arrays.asList(BENEATH), ON_TILE, Arrays.asList(SIGHT), LAST);
        List<String> tip = Arrays.asList(EXTENT, SUMMARY, ABILITIES, EXPLAINED, INTERFUSIONS, MEANINGS, GROUND_EXPLAINED);
        tile(a, "enemy", join(unit, after), tip);
        List<String> hero = join(unit, Arrays.asList(ACTIONS, SWIFT, RELATION, PLAYER), after);
        a.readout(Announcements.TILES, "hero", hero);
        a.off("tiles.hero", SWIFT, RELATION);
        a.buffer("hero", join(hero, tip));
        tile(a, "ally", join(unit, Arrays.asList(RELATION, PLAYER), after), tip);
        a.off("tiles.ally", RELATION);

        List<String> rest = join(ON_TILE, Arrays.asList(SIGHT), LAST);
        List<String> thing = Arrays.asList(VITALS, COVER, SUMMARY, ABILITIES, EXPLAINED, INTERFUSIONS, MEANINGS,
                GROUND_EXPLAINED);
        List<String> scenery = join(Arrays.asList(LABEL, COVER), VITAL);
        a.readout(Announcements.TILES, "scenery", join(scenery, rest));
        a.off("tiles.scenery", COVER, HEALTH, ARMOR, WARDING);
        // Its vitals and cover are lines of their own here.
        a.buffer("scenery", join(Arrays.asList(LABEL), rest, thing));
        for (String solid : new String[] {"wall", "barrier"}) {
            a.readout(Announcements.TILES, solid, join(Arrays.asList(LABEL, COVER), rest));
            a.off("tiles." + solid, COVER);
            a.buffer(solid, join(Arrays.asList(LABEL), rest, thing));
        }
        for (String plain : new String[] {"door", "pit", "floor"}) {
            tile(a, plain, join(Arrays.asList(LABEL), rest), thing);
        }
        tile(a, "unexplored", join(Arrays.asList(LABEL, SIGHT), ON_TILE, LAST), thing);
        // Told with the path, by its key: on every tile it is too much.
        for (String kind : new String[] {"enemy", "hero", "ally", "scenery", "wall", "barrier", "door", "pit", "floor",
                "unexplored"}) {
            a.off("tiles." + kind, REACH, WALLING_CHANGE);
        }

        List<String> land = Arrays.asList(CROSSING, LABEL, GOALS, LAND_STATE, SITES, LANDMARKS, PROVIDES, THREATS, INCURSION, DEFENSE, HEROES,
                WORK, PROGRESS, JOBS, WATCHED, ARRIVAL, WAY, TERRAIN);
        a.readout(Announcements.MAP, LAND, join(land, Arrays.asList(EXITS)));
        List<String> mapTip = Arrays.asList(VITALS, SUMMARY, ABILITIES, EXPLAINED, INTERFUSIONS, MEANINGS);
        List<String> around = Arrays.asList(ROUTES, NEIGHBOURS, REGION);
        a.buffer(LAND, join(land, Arrays.asList(EXITS), mapTip, around));
        List<String> unscouted = Arrays.asList(CROSSING, LABEL, GOALS, LAND_STATE, THREATS, INCURSION, DEFENSE, HEROES,
                WORK, PROGRESS, JOBS, WATCHED, ARRIVAL, WAY, TERRAIN, EXITS);
        a.readout(Announcements.MAP, UNSCOUTED, unscouted);
        a.buffer(UNSCOUTED, join(unscouted, mapTip, around));
        List<String> border = Arrays.asList(CROSSING, LABEL, WORK, WATCHED, WAY, EXITS);
        a.readout(Announcements.MAP, BORDER, border);
        a.buffer(BORDER, join(border, mapTip, Arrays.asList(NEIGHBOURS)));
        List<String> mapHero = join(Arrays.asList(LABEL, OCCUPATION), VITAL, Arrays.asList(TASK, DESTINATION, DAYS_LEFT, PLACE, PLAYER));
        a.readout(Announcements.MAP, MAP_HERO, join(mapHero, Arrays.asList(AnnouncementKinds.POSITION)));
        a.buffer(MAP_HERO, join(mapHero, Arrays.asList(ROUTES), mapTip));
        a.readout(Announcements.MAP, STOP, Arrays.asList(MARKED, LABEL, STOP_STATE, LEADS_TO, GIVES_UP,
                AnnouncementKinds.POSITION));

        a.readout(Announcements.READOUTS, ABILITY, Arrays.asList(LABEL, AnnouncementKinds.ROLE, STATS, SOURCE,
                USES, COOLDOWN, AnnouncementKinds.SELECTED, AnnouncementKinds.ENABLED, AnnouncementKinds.POSITION));
        a.buffer(ABILITY, Arrays.asList(LABEL, STATS, SOURCE, USES, COOLDOWN, AnnouncementKinds.SELECTED,
                AnnouncementKinds.ENABLED, SUMMARY));

        a.readout(Announcements.GLANCES, "afar", Arrays.asList(WHAT, WAY, COORDS));
        a.off(AFAR, COORDS);
        a.readout(Announcements.GLANCES, "around", Arrays.asList(SIDES), false)
                .add(new ChoiceSetting(DETAIL, Setting.loc("settings." + DETAIL), options(FULL, NAMES), FULL));
        a.readout(Announcements.GLANCES, "vitals", join(Arrays.asList(LABEL), VITAL));
        a.off(GLANCE_VITALS, LABEL);
        a.readout(Announcements.GLANCES, "conditions", Arrays.asList(LABEL, CONDITIONS, WALLING));
        a.off(GLANCE_CONDITIONS, LABEL);
        a.readout(Announcements.GLANCES, "actions", Arrays.asList(LABEL, ACTIONS, SWIFT));
        a.readout(Announcements.GLANCES, "enemies", join(Arrays.asList(LABEL), VITAL, Arrays.asList(CONDITIONS, WALLING,
                WAY, COORDS)));
        a.off(GLANCE_ENEMIES, ARMOR, WARDING, CONDITIONS, WALLING, COORDS);
        a.readout(Announcements.GLANCES, "heroes", join(Arrays.asList(LABEL), VITAL, Arrays.asList(CONDITIONS, WALLING,
                ACTIONS, SWIFT, WAY, COORDS)));
        a.off(GLANCE_HEROES, ARMOR, WARDING, CONDITIONS, WALLING, SWIFT, COORDS);
    }

    private static void tile(Announcements a, String kind, List<String> spoken, List<String> tip) {
        a.readout(Announcements.TILES, kind, spoken);
        a.buffer(kind, join(spoken, tip));
    }

    private static List<ChoiceSetting.Option> options(String... keys) {
        List<ChoiceSetting.Option> out = new ArrayList<ChoiceSetting.Option>();
        for (String key : keys) {
            out.add(new ChoiceSetting.Option(key, Setting.loc("wording." + key)));
        }
        return out;
    }

    @SafeVarargs
    private static List<String> join(List<String>... lists) {
        List<String> out = new ArrayList<String>();
        for (List<String> list : lists) {
            out.addAll(list);
        }
        return out;
    }
}
