package wm.module.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.Relationships;
import com.worldwalkergames.legacy.game.common.ui.AbilityIcon;
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.Faction;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.screens.Actors;
import wm.module.screens.EventParts;
import wm.module.settings.ModSettings;
import wm.module.settings.Parts;

/** Units and scenery in words, from their components and the game's own phrases. */
public final class Units {
    private Units() {
    }

    /** Null for what has no name, such as the bare marker of an escape zone: the game gives the start of its id. */
    public static String name(LegacyViewDependencies d, Entity e) {
        String name = e == null ? null : d.gameStrings.bestName(d.entities, e);
        return name == null || name.equals(e.id.toString().substring(0, 8)) ? null : Actors.clean(name);
    }

    /** Whether the player commands it (shared control counts). */
    public static boolean mine(LegacyViewDependencies d, Entity e) {
        Controlled c = Controlled.any(e);
        LocalPlayer me = LocalPlayer.any(d.entities);
        return c != null && me != null && me.player != null && c.isControlledByPlayer(me.player.id, false);
    }

    /** Whether it is the player's side to act. */
    static boolean myTurn(LegacyViewDependencies d) {
        LocalPlayer me = LocalPlayer.any(d.entities);
        com.worldwalkergames.legacy.game.mission.model.Turns turns = d.entities.only(com.worldwalkergames.legacy.game.mission.model.Turns.class);
        return me != null && me.participant != null && turns != null
                && me.participant.factionId.equals(turns.currentFactionId());
    }

    public static boolean present(Entity e) {
        Status s = Status.any(e);
        Controlled c = Controlled.any(e);
        return s != null && s.isAlive() && (c == null || c.active);
    }

    /** Whether it stands with the player: of their side, of none, or of one that takes their part. */
    static boolean friendly(LegacyViewDependencies d, Entity e) {
        com.worldwalkergames.engine.EID theirs = Controlled.getFactionId(e);
        LocalPlayer me = LocalPlayer.any(d.entities);
        if (theirs == null || me != null && me.participant != null && theirs.equals(me.participant.factionId)) {
            return true;
        }
        // The game's health bars take a rescued villager for a foe: another side is not always the other side.
        Entity side = d.entities.entity(theirs);
        Faction faction = side == null ? null : (Faction) side.anyComponent(Faction.class);
        return faction != null && (faction.role == Faction.FactionRole.BYSTANDER_ALLY
                || faction.role == Faction.FactionRole.HERO);
    }

    /** Whose it is, by the names of the events' settings; null for a thing of no side. */
    public static String side(LegacyViewDependencies d, Entity e) {
        return e == null || !e.contains(com.worldwalkergames.legacy.game.model.Individual.class) ? null
                : mine(d, e) ? EventParts.YOURS : friendly(d, e) ? EventParts.ALLIES : EventParts.ENEMIES;
    }

    /** "9/9 Health", "1 Armor", as the game's unit tooltip counts them, each worded as readout id has it. */
    static void vitals(LegacyViewDependencies d, Status s, String id, Map<String, String> out) {
        GameStrings strings = d.gameStrings;
        int max = (int) s.getStat(Stats.HEALTH);
        if (max > 0) {
            int now = max - (int) s.getStat(Stats.INJURY) + shield(s);
            out.put(Parts.HEALTH, worded(id, Parts.HEALTH,
                    strings.ui("characterTip.health", String.valueOf(now), String.valueOf(max)), now, max, false));
        }
        protection(out, id, strings, Parts.ARMOR, "characterTip.armor", (int) s.getStat(Stats.ARMOR),
                (int) s.getStat(Stats.TEMP_ARMOR) - (int) s.getStat(Stats.SHRED));
        protection(out, id, strings, Parts.WARDING, "characterTip.warding", (int) s.getStat(Stats.WARDING),
                (int) s.getStat(Stats.TEMP_WARDING) - (int) s.getStat(Stats.WARDING_SHRED));
    }

    /** Temporary health, which the game counts with the rest. */
    static int shield(Status s) {
        return Math.max(0, (int) Math.floor(s.getStat(Stats.TEMP_HP) + s.getStat(Stats.SHIELD) + s.getTempShield()));
    }

    // Of one with no armor of its own the game's bar shows what is temporary, and its tooltip nothing.
    private static void protection(Map<String, String> out, String id, GameStrings strings, String part, String key,
            int full, int change) {
        int now = Math.max(full + change, 0);
        if (full > 0 || now > 0) {
            boolean plain = now == full || full <= 0;
            out.put(part, worded(id, part, plain ? strings.ui(key, String.valueOf(now))
                    : strings.ui(key + "Fraction", String.valueOf(now), String.valueOf(full)), now, full, plain));
        }
    }

    // In the game's words, "5/8", or "5".
    private static String worded(String id, String part, String whole, int now, int full, boolean plain) {
        String how = ModSettings.get().announcements.chosen(id, part);
        return Parts.NUMBER.equals(how) || Parts.SHORT.equals(how) && plain ? String.valueOf(now)
                : Parts.SHORT.equals(how) ? now + "/" + full : Actors.clean(whole);
    }

    /**
     * What helps or hinders it now, "Pinned", "Poisoned x2": what the game's
     * tooltip lists with its good and bad marks, in its order, the same name
     * once, and the game's own count where that is more than one. What a
     * calamity gave its kind is there for good, and left to the review.
     */
    private static String conditions(LegacyViewDependencies d, Status s, String how) {
        List<AspectInstance> all = new ArrayList<AspectInstance>();
        for (AspectInstance a : s.aspects.values()) {
            if ((a.aspect.boostType == Aspect.BoostType.ADVANTAGE && !Parts.HARMFUL.equals(how)
                    || a.aspect.boostType == Aspect.BoostType.DISADVANTAGE)
                    && a.aspect.listImportance >= 0 && a.aspect.origin != Aspect.Origin.CALAMITY) {
                all.add(a);
            }
        }
        Collections.sort(all, new Comparator<AspectInstance>() {
            @Override
            public int compare(AspectInstance a, AspectInstance b) {
                int kind = b.aspect.boostType.compareTo(a.aspect.boostType); // what harms first
                return kind != 0 ? kind : Float.compare(b.aspect.listImportance, a.aspect.listImportance);
            }
        });
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        for (AspectInstance a : all) {
            String name = Actors.clean(d.gameStrings.aspectName(d.entities, a.aspect.id, s.id()));
            if (name != null) {
                Integer before = counts.get(name);
                int n = before != null || a.aspect.showValue ? (int) a.value : 1;
                counts.put(name, before == null ? n : before + n);
            }
        }
        if (counts.isEmpty()) {
            return null;
        }
        if (Parts.COUNT.equals(how)) {
            return Loc.get("ui", counts.size() == 1 ? "unit.condition" : "unit.conditions", "n", counts.size());
        }
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            out.add(e.getValue() <= 1 ? e.getKey()
                    : Loc.get("ui", "cards.count", "who", e.getKey(), "n", e.getValue()));
        }
        return Actors.join(out);
    }

    /** Name, vitals, buffs and debuffs, and for the player's own the actions left. */
    static void facts(LegacyViewDependencies d, Entity e, String id, Map<String, String> out) {
        out.put(Parts.LABEL, name(d, e));
        Status s = Status.any(e);
        if (s != null) {
            vitals(d, s, id, out);
            out.put(Parts.CONDITIONS, conditions(d, s, ModSettings.get().announcements.chosen(id, Parts.CONDITIONS)));
            if (s.hasAspect("walling")) {
                out.put(Parts.WALLING, Loc.get("ui", "unit.walling"));
            }
            if (mine(d, e)) {
                int left = (int) s.getStat(Stats.ACTIONS);
                out.put(Parts.ACTIONS, Loc.get("ui", left == 1 ? "unit.action" : "unit.actions", "n", left));
                if (left > 0 && !s.hasAspect("usedFreeAction")) {
                    out.put(Parts.SWIFT, Loc.get("ui", "unit.swift"));
                }
            }
            out.put(Parts.RELATION, relation(d, e));
            player(d, e, out);
        }
    }

    // "friend of Arthtia, level 4, adjacent": the mark the game draws by a hero's bar while another is in hand.
    // Its friend's mark is filled in where the two are side by side.
    private static String relation(LegacyViewDependencies d, Entity e) {
        com.worldwalkergames.legacy.game.common.UISelectionState selection =
                com.worldwalkergames.legacy.game.common.UISelectionState.any(d.entities);
        Entity hero = selection == null ? null : d.entities.entity(selection.selectedEntity());
        Relationships all = hero == null || hero == e ? null : Relationships.any(e);
        for (int i = 0; all != null && i < all.ships.size; i++) {
            Relationships.Ship ship = all.ships.get(i);
            if (!hero.id.equals(ship.with) || ship.tier <= 0 || ship.type != Relationships.RelationshipType.friend
                    && ship.type != Relationships.RelationshipType.rival
                    && ship.type != Relationships.RelationshipType.lover) {
                continue;
            }
            com.worldwalkergames.legacy.game.mission.model.MapLocation a =
                    com.worldwalkergames.legacy.game.mission.model.MapLocation.any(e);
            com.worldwalkergames.legacy.game.mission.model.MapLocation b =
                    com.worldwalkergames.legacy.game.mission.model.MapLocation.any(hero);
            String said = Loc.get("ui", "relation." + ship.type.name(), "who",
                    Actors.clean(d.gameStrings.shortName(d.entities, hero)), "n", ship.tier);
            return ship.type == Relationships.RelationshipType.friend && a != null && b != null
                    && a.distanceTo(b.x, b.y) <= 1.1f
                    ? Actors.join(Arrays.asList(said, Loc.get("ui", "ability.adjacent"))) : said;
        }
        return null;
    }

    /** What a key tells of it, as the player arranged glance id; here: where the way to it is told from, or null. */
    public static String glance(LegacyViewDependencies d, Entity e, String id, Board.Spot here) {
        Map<String, String> facts = new HashMap<String, String>();
        facts(d, e, id, facts);
        com.worldwalkergames.legacy.game.mission.model.MapLocation at =
                com.worldwalkergames.legacy.game.mission.model.MapLocation.any(e);
        if (here != null && at != null) {
            Board board = Board.of(d);
            Board.Spot there = board.spot(at);
            facts.put(Parts.WAY, here.equals(there) ? Loc.get("ui", "overland.here") : Board.way(here, there));
            facts.put(Parts.COORDS, board.coords(there.x, there.y));
        }
        return ModSettings.get().announcements.compose(id, facts);
    }

    static void player(LegacyViewDependencies d, Entity e, Map<String, String> out) {
        String other = Company.commander(d, e);
        if (other != null) {
            out.put(Parts.PLAYER, Loc.get("ui", "unit.player", "who", other));
        }
    }

    // ---- the game's own tooltip, by what its lines are ----

    /** The lines of the game's tooltip for it, abilities and all, by {@link Parts}, its name left out. */
    public static Map<String, List<String>> sections(LegacyViewDependencies d, Entity e, EntityTooltip.Mode mode) {
        Map<String, List<String>> out = new HashMap<String, List<String>>();
        EntityTooltip tip = tip(d, e, mode);
        Table body = Game.field(tip, EntityTooltip.class, "tooltipBody");
        if (body == null) {
            return out; // the player has the game's tooltips off
        }
        String sheet = Actors.clean(d.gameStrings.ui("tooltip.characterSheet")); // a mouse's way in
        List<Actor> rows = Arrays.asList(body.getChildren().toArray());
        // What helps and hinders it is the last of the plain tables, there even when empty.
        int boosts = -1;
        for (int i = 0; i < rows.size(); i++) {
            boosts = rows.get(i).getClass() == Table.class && !iconed(rows.get(i), 2) ? i : boosts;
        }
        boolean divided = false;
        for (int i = 0; i < rows.size(); i++) {
            Actor row = rows.get(i);
            if (row instanceof Image) {
                divided = true;
                continue;
            }
            List<String> lines = Actors.shownLines(row);
            lines.remove(sheet);
            if (lines.isEmpty()) {
                continue;
            }
            if (divided && i == boosts) {
                boosts(d, tip, lines, out);
            } else if (divided) {
                add(out, Parts.ABILITIES, lines);
            } else if (i == 0) {
                // The name is said already, but for what has more to its title than that.
                lines.remove(name(d, e));
                add(out, Parts.SUMMARY, lines);
            } else if (row.getClass() == Table.class) {
                add(out, Parts.VITALS, lines);
            } else {
                add(out, covers(d, lines.get(0)) ? Parts.COVER : Parts.SUMMARY, lines);
            }
        }
        List<Actor> parts = Arrays.asList(tip.getChildren().toArray());
        for (Actor part : parts) {
            if (part != body) {
                add(out, Parts.MEANINGS, Actors.shownLines(part));
            }
        }
        add(out, Parts.MEANINGS, Actors.definitions(tip));
        // The game draws this between the two, and has it in no tooltip.
        Status status = Status.any(e);
        List<String> walls = new ArrayList<String>();
        for (AspectInstance a : status == null ? new ArrayList<AspectInstance>() : status.aspects.values()) {
            if (a.aspect.id.startsWith("wallingWith|") && a.value > 0) {
                walls.add(Actors.clean(d.gameStrings.aspectName(d.entities, a.aspect.id, status.id())));
            }
        }
        if (!walls.isEmpty()) {
            walls.add(Actors.clean(d.gameStrings.aspectBlurb(status, "walling", d.entities)));
            add(out, Parts.EXPLAINED, walls);
        }
        return out;
    }

    // An ability's row is its icon and its line; the table of boosts holds many of either, or none.
    private static boolean iconed(Actor row, int most) {
        com.badlogic.gdx.utils.SnapshotArray<Actor> inside = ((Table) row).getChildren();
        return inside.size > 0 && inside.size <= most && inside.first() instanceof AbilityIcon;
    }

    private static boolean covers(LegacyViewDependencies d, String line) {
        for (String key : new String[] {"characterTip.goodCover", "characterTip.midCover", "characterTip.noCover"}) {
            if (line.equals(Actors.clean(d.gameStrings.ui(key)))) {
                return true;
            }
        }
        return false;
    }

    // The game lists what can be interfused with after all else.
    private static void boosts(LegacyViewDependencies d, EntityTooltip tip, List<String> lines,
            Map<String, List<String>> out) {
        com.badlogic.gdx.utils.Array<AspectInstance> fusing = Game.field(tip, EntityTooltip.class,
                "interfuseAspectsToList");
        int from = lines.size();
        if (fusing != null && fusing.size > 0) {
            String first = Actors.clean(d.gameStrings.aspectName(d.entities, fusing.first().aspect.id));
            for (int i = lines.size() - 1; first != null && i >= 0; i--) {
                from = lines.get(i).startsWith(first) ? i : from;
            }
        }
        add(out, Parts.EXPLAINED, lines.subList(0, from));
        add(out, Parts.INTERFUSIONS, lines.subList(from, lines.size()));
    }

    private static void add(Map<String, List<String>> out, String part, List<String> lines) {
        if (!lines.isEmpty()) {
            List<String> before = out.get(part);
            if (before == null) {
                before = new ArrayList<String>();
                out.put(part, before);
            }
            before.addAll(lines);
        }
    }

    private static EntityTooltip tip(LegacyViewDependencies d, Entity e, EntityTooltip.Mode mode) {
        com.worldwalkergames.util.Iteration sweep = Actors.sweep(d);
        boolean was = sweep.active;
        sweep.active = false;
        try {
            EntityTooltip tip = new EntityTooltip(d, mode);
            tip.setCharacter(e);
            return tip;
        } finally {
            sweep.active = was;
        }
    }

    /** The game's own tooltip for it, abilities and all, a line each. */
    public static List<String> tooltip(LegacyViewDependencies d, Entity e, EntityTooltip.Mode mode) {
        EntityTooltip tip = tip(d, e, mode);
        List<String> lines = Actors.lines(tip);
        lines.remove(Actors.clean(d.gameStrings.ui("tooltip.characterSheet"))); // a mouse's way in
        return lines;
    }
}
