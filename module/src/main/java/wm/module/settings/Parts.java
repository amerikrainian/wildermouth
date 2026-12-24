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
    public static final String ACTIONS = "actions";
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
    public static final String COORDS = "coords";

    // ---- a land, a hero on the map, a stop of the Omenroad ----
    public static final String CROSSING = "crossing";
    public static final String LAND_STATE = "land_state";
    public static final String SITES = "sites";
    public static final String THREATS = "threats";
    public static final String INCURSION = "incursion";
    public static final String DEFENSE = "defense";
    public static final String HEROES = "heroes";
    public static final String WORK = "work";
    public static final String ARRIVAL = "arrival";
    public static final String WAY = "way";
    public static final String TERRAIN = "terrain";
    public static final String EXITS = "exits";
    public static final String OCCUPATION = "occupation";
    public static final String TASK = "task";
    public static final String DAYS_LEFT = "days_left";
    public static final String PLACE = "place";
    public static final String MARKED = "marked";
    public static final String STOP_STATE = "stop_state";
    public static final String LEADS_TO = "leads_to";
    public static final String GIVES_UP = "gives_up";

    // ---- an ability ----
    public static final String STATS = "stats";
    public static final String SOURCE = "source";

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
    public static final String MAP_HERO = "map_hero";
    public static final String STOP = "stop";
    public static final String ABILITY = "ability";

    /** A point of interest heard from where the player is. */
    public static final String AFAR = Announcements.GLANCES + ".afar";
    /** S on the board. */
    public static final String AROUND = Announcements.GLANCES + ".around";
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
    private static final List<String> LAST = Arrays.asList(AIM, FORECAST, COORDS);
    private static final List<String> VITAL = Arrays.asList(HEALTH, ARMOR, WARDING);

    static void declare(Announcements a) {
        a.runsOn(SIZE);
        for (String number : VITAL) {
            a.choice(number, WORDING, options(FULL, SHORT, NUMBER));
        }
        a.choice(CONDITIONS, WORDING, options(FULL, HARMFUL, COUNT));
        a.choice(FORECAST, WORDING, options(FULL, CHANCE));

        List<String> unit = join(Arrays.asList(LABEL, SIZE), VITAL, Arrays.asList(CONDITIONS));
        List<String> after = join(Arrays.asList(BENEATH), ON_TILE, Arrays.asList(SIGHT), LAST);
        List<String> tip = Arrays.asList(EXTENT, SUMMARY, ABILITIES, EXPLAINED, INTERFUSIONS, MEANINGS, GROUND_EXPLAINED);
        tile(a, "enemy", join(unit, after), tip);
        tile(a, "hero", join(unit, Arrays.asList(ACTIONS, PLAYER), after), tip);
        tile(a, "ally", join(unit, Arrays.asList(PLAYER), after), tip);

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

        List<String> land = Arrays.asList(CROSSING, LABEL, GOALS, LAND_STATE, SITES, THREATS, INCURSION, DEFENSE, HEROES,
                WORK, ARRIVAL, WAY, TERRAIN);
        a.readout(Announcements.MAP, LAND, join(land, Arrays.asList(EXITS)));
        List<String> mapTip = Arrays.asList(VITALS, SUMMARY, ABILITIES, EXPLAINED, INTERFUSIONS, MEANINGS);
        a.buffer(LAND, join(land, Arrays.asList(EXITS), mapTip, Arrays.asList(ROUTES, NEIGHBOURS, REGION)));
        List<String> hero = join(Arrays.asList(LABEL, OCCUPATION), VITAL, Arrays.asList(TASK, DAYS_LEFT, PLACE, PLAYER));
        a.readout(Announcements.MAP, MAP_HERO, join(hero, Arrays.asList(AnnouncementKinds.POSITION)));
        a.buffer(MAP_HERO, join(hero, mapTip));
        a.readout(Announcements.MAP, STOP, Arrays.asList(MARKED, LABEL, STOP_STATE, LEADS_TO, GIVES_UP,
                AnnouncementKinds.POSITION));

        a.readout(Announcements.READOUTS, ABILITY, Arrays.asList(LABEL, AnnouncementKinds.ROLE, STATS, SOURCE,
                AnnouncementKinds.SELECTED, AnnouncementKinds.ENABLED, AnnouncementKinds.POSITION));
        a.buffer(ABILITY, Arrays.asList(LABEL, STATS, SOURCE, AnnouncementKinds.SELECTED, AnnouncementKinds.ENABLED,
                SUMMARY));

        a.readout(Announcements.GLANCES, "afar", Arrays.asList(WHAT, WAY, COORDS));
        a.off(AFAR, COORDS);
        a.readout(Announcements.GLANCES, "around", Arrays.asList(SIDES), false)
                .add(new ChoiceSetting(DETAIL, Setting.loc("settings." + DETAIL), options(FULL, NAMES), FULL));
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
