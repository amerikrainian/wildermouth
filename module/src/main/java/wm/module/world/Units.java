package wm.module.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.loc.Loc;
import wm.module.screens.Actors;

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

    /** "9/9 Health, 1 Armor": as the game's unit tooltip counts them. */
    public static List<String> vitals(LegacyViewDependencies d, Status s) {
        List<String> out = new ArrayList<String>();
        GameStrings strings = d.gameStrings;
        int max = (int) s.getStat(Stats.HEALTH);
        if (max > 0) {
            int shield = (int) Math.floor(s.getStat(Stats.TEMP_HP) + s.getStat(Stats.SHIELD) + s.getTempShield());
            int now = max - (int) s.getStat(Stats.INJURY) + Math.max(0, shield);
            out.add(Actors.clean(strings.ui("characterTip.health", String.valueOf(now), String.valueOf(max))));
        }
        protection(out, strings, "characterTip.armor", (int) s.getStat(Stats.ARMOR),
                (int) s.getStat(Stats.TEMP_ARMOR) - (int) s.getStat(Stats.SHRED));
        protection(out, strings, "characterTip.warding", (int) s.getStat(Stats.WARDING),
                (int) s.getStat(Stats.TEMP_WARDING) - (int) s.getStat(Stats.WARDING_SHRED));
        return out;
    }

    private static void protection(List<String> out, GameStrings strings, String key, int full, int change) {
        if (full > 0) {
            int now = Math.max(full + change, 0);
            out.add(Actors.clean(now == full ? strings.ui(key, String.valueOf(now))
                    : strings.ui(key + "Fraction", String.valueOf(now), String.valueOf(full))));
        }
    }

    /**
     * What helps or hinders it now, "Pinned", "Poisoned x2": what the game's
     * tooltip lists with its good and bad marks, in its order, the same name
     * once, and the game's own count where that is more than one. What a
     * calamity gave its kind is there for good, and left to the review.
     */
    public static List<String> conditions(LegacyViewDependencies d, Status s) {
        List<AspectInstance> all = new ArrayList<AspectInstance>();
        for (AspectInstance a : s.aspects.values()) {
            if ((a.aspect.boostType == Aspect.BoostType.ADVANTAGE || a.aspect.boostType == Aspect.BoostType.DISADVANTAGE)
                    && a.aspect.listImportance >= 0 && a.aspect.origin != Aspect.Origin.CALAMITY) {
                all.add(a);
            }
        }
        Collections.sort(all, new Comparator<AspectInstance>() {
            @Override
            public int compare(AspectInstance a, AspectInstance b) {
                int kind = a.aspect.boostType.compareTo(b.aspect.boostType);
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
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            out.add(e.getValue() <= 1 ? e.getKey()
                    : Loc.get("ui", "cards.count", "who", e.getKey(), "n", e.getValue()));
        }
        return out;
    }

    /** Actions left to a unit of the player's. */
    public static String actions(Status s) {
        int left = (int) s.getStat(Stats.ACTIONS);
        return Loc.get("ui", left == 1 ? "unit.action" : "unit.actions", "n", left);
    }

    /** The game's own tooltip for it, abilities and all, a line each. */
    public static List<String> tooltip(LegacyViewDependencies d, Entity e,
            com.worldwalkergames.legacy.game.common.ui.EntityTooltip.Mode mode) {
        com.worldwalkergames.legacy.game.common.ui.EntityTooltip tip =
                new com.worldwalkergames.legacy.game.common.ui.EntityTooltip(d, mode);
        tip.setCharacter(e);
        List<String> lines = Actors.lines(tip);
        lines.remove(Actors.clean(d.gameStrings.ui("tooltip.characterSheet"))); // a mouse's way in
        return lines;
    }

    /** One line: name, vitals, buffs and debuffs, and for the player's own the actions left. */
    public static String line(LegacyViewDependencies d, Entity e) {
        return line(d, e, null);
    }

    /** The same, with its size after the name, "Gorgon 2x2"; null for a unit of one tile. */
    static String line(LegacyViewDependencies d, Entity e, String size) {
        List<String> parts = new ArrayList<String>();
        String name = name(d, e);
        parts.add(name == null || size == null ? name : name + " " + size);
        Status s = Status.any(e);
        if (s != null) {
            parts.addAll(vitals(d, s));
            parts.addAll(conditions(d, s));
            if (mine(d, e)) {
                parts.add(actions(s));
            }
            String other = Company.commander(d, e);
            if (other != null) {
                parts.add(Loc.get("ui", "unit.player", "who", other));
            }
        }
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }
}
