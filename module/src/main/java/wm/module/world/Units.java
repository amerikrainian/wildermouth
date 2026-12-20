package wm.module.world;

import java.util.ArrayList;
import java.util.List;

import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.status.Stats;
import com.worldwalkergames.legacy.game.model.status.Status;

import wm.core.loc.Loc;
import wm.module.screens.Actors;

/** Units and scenery in words, from their components and the game's own phrases. */
public final class Units {
    private Units() {
    }

    public static String name(LegacyViewDependencies d, Entity e) {
        return e == null ? null : Actors.clean(d.gameStrings.bestName(d.entities, e));
    }

    /** Whether the player commands it (shared control counts). */
    public static boolean mine(LegacyViewDependencies d, Entity e) {
        Controlled c = Controlled.any(e);
        LocalPlayer me = LocalPlayer.any(d.entities);
        return c != null && me != null && me.player != null && c.isControlledByPlayer(me.player.id, false);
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

    /** One line: name, vitals, and for the player's own the actions left. */
    public static String line(LegacyViewDependencies d, Entity e) {
        List<String> parts = new ArrayList<String>();
        parts.add(name(d, e));
        Status s = Status.any(e);
        if (s != null) {
            parts.addAll(vitals(d, s));
            if (mine(d, e)) {
                parts.add(actions(s));
            }
        }
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }
}
