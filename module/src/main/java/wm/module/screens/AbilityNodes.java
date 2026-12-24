package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.expressions.RangeUtil;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.ActionLookupHost;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.AbilityBar;
import com.worldwalkergames.legacy.game.common.ui.AbilityButton;
import com.worldwalkergames.legacy.game.common.ui.AbilityTooltip;
import com.worldwalkergames.legacy.game.model.effect.AbilityTarget;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.item.Item;
import com.worldwalkergames.tags.TagUtil;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.module.Game;
import wm.module.settings.Parts;

/** The ability bar, of a hero in a mission or a place on the map: the same widget, read from its actions. */
public final class AbilityNodes {
    static final Object STOP = "abilities";

    /** After the player picks an ability: where it wants its target, if it does. */
    interface Chosen {
        void chosen(UISelectionState selection);
    }

    private final GraphNavigator nav;
    private final Set<ControlId> listed = new HashSet<ControlId>();

    AbilityNodes(GraphNavigator nav) {
        this.nav = nav;
    }

    /** The player goes elsewhere of their own accord: the focus is not to be kept among the abilities. */
    void leave() {
        listed.clear();
    }

    /** One stop of the bar's abilities, or the note the game draws in their place. */
    void emit(GraphBuilder b, LegacyViewDependencies d, AbilityBar bar, Chosen then, ControlId home) {
        // An ability used up leaves the focus on what is left to do, else on the map where it was used:
        // falling onto a neighbouring place would select that.
        boolean held = nav.focusedId() != null && listed.contains(nav.focusedId());
        listed.clear();
        ControlId first = bar == null ? null : list(b, d, bar, then);
        if (held && !listed.contains(nav.focusedId())) {
            nav.focusNode(first != null ? first : home, true);
        }
    }

    private ControlId list(GraphBuilder b, LegacyViewDependencies d, AbilityBar bar, Chosen then) {
        Array<AbilityButton> buttons = Game.field(bar, AbilityBar.class, "buttons");
        com.worldwalkergames.ui.NiceLabel note = Game.field(bar, AbilityBar.class, "emptyBarNote");
        String empty = note != null && note.isVisible() ? Actors.ownText(note) : null;
        if (buttons.size == 0 && empty == null) {
            return null;
        }
        b.beginStop(STOP);
        ControlId first = null;
        for (int i = 0; i < buttons.size; i++) {
            String id = buttons.get(i).getPotentialAction().getEffectId();
            ControlId key = ControlId.structural(CompositeKey.of("ability", id, i));
            b.addItem(key, node(d, buttons.get(i), then));
            listed.add(key);
            first = first == null ? key : first;
        }
        if (buttons.size == 0) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            vt.announcements = Arrays.asList(ActorNodes.part(empty, AnnouncementKinds.LABEL));
            b.addItem(ControlId.structural("ability.none"), vt);
        }
        return first;
    }

    public static String name(LegacyViewDependencies d, PotentialAction action) {
        return Actors.clean(d.gameStrings.abilityLongName(action.effect, d.entities, action));
    }

    /**
     * "6 damage, adjacent, 2 knockback": the game's own line for the attack
     * with the weapon it uses, and the reach it leaves unsaid when that is
     * only the tiles beside.
     */
    private static String attack(LegacyViewDependencies d, PotentialAction action, Entity self) {
        Entity weapon = d.entities.entity(action.getFirstEntity(Role.weapon));
        Item item = weapon == null ? null : Item.any(weapon);
        String stats = Actors.clean(d.gameStrings.getAttackStats(d.entities, self, action.effect, item, false));
        if (stats == null || !adjacent(d, action.effect, self, weapon)) {
            return stats;
        }
        String adjacent = Loc.get("ui", "ability.adjacent");
        String separator = d.gameStrings.ui("abilityDescriptionSeparator") + " ";
        int damage = stats.indexOf(separator);
        return damage < 0 ? stats + separator + adjacent
                : stats.substring(0, damage) + separator + adjacent + stats.substring(damage);
    }

    // The game says a range only from 2 up.
    private static boolean adjacent(LegacyViewDependencies d, Effect effect, Entity self, Entity weapon) {
        AbilityTarget target = effect.getTargetByRole(Role.target);
        if (target == null || target.range == null || effect.info == null || !TagUtil.contains(effect.info.tags, "melee")
                || effect.ability != null && effect.ability.extraUI != null
                        && effect.ability.extraUI.overrideRangeShown != null) {
            return false;
        }
        RoleMap roles = RoleMap.with(Role.attacker, self).add(Role.self, self);
        if (weapon != null) {
            roles.add(Role.weapon, weapon);
        }
        ActionLookupHost host = new ActionLookupHost(roles);
        host.setEntities(d.entities);
        return (int) target.range.asFloat(host, RangeUtil.maxRandom) == 1;
    }

    // Drawn on the button in a circle, and nowhere in words.
    private static Integer number(AbilityButton button, String label) {
        com.worldwalkergames.ui.NiceLabel drawn = Game.field(button, AbilityButton.class, label);
        String text = drawn == null ? null : Actors.clean(drawn.getText().toString());
        return text == null || !text.matches("-?\\d+") ? null : Integer.valueOf(text);
    }

    private static boolean cooling(Entity self, PotentialAction action) {
        com.worldwalkergames.legacy.game.model.status.Status status = self == null ? null
                : com.worldwalkergames.legacy.game.model.status.Status.any(self);
        return status != null && status.hasAspect("cooldown|" + action.effect.id);
    }

    private static NodeVtable node(final LegacyViewDependencies d, final AbilityButton button, final Chosen then) {
        final PotentialAction action = button.getPotentialAction();
        final Entity self = d.entities.entity(action.getFirstEntity(Role.self));
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.readout = Parts.ABILITY;
        vt.buffer = Parts.ABILITY;
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return name(d, action);
                    }
                }, AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return self == null || action.effect.verb != Effect.Verb.ATTACK ? null
                                : attack(d, action, self);
                    }
                }, Parts.STATS),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return wm.module.world.Board.source(d, action);
                    }
                }, Parts.SOURCE),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        Integer left = number(button, "remainingUsesLabel");
                        return left == null ? null : Loc.get("ui", left == 1 ? "ability.use_left" : "ability.uses_left",
                                "n", Math.max(0, left));
                    }
                }, Parts.USES),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        Integer turns = cooling(self, action) ? number(button, "cooldownLabel") : null;
                        return turns == null || turns <= 0 ? null
                                : Loc.get("ui", turns == 1 ? "ability.ready_in_one" : "ability.ready_in", "n", turns);
                    }
                }, Parts.COOLDOWN),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        UISelectionState s = UISelectionState.any(d.entities);
                        return s != null && action.equals(s.getSelectedAction()) ? Loc.get("ui", "state.selected")
                                : null;
                    }
                }, AnnouncementKinds.SELECTED),
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return button.isEnabled() ? null : Loc.get("ui", "state.unavailable");
                    }
                }, AnnouncementKinds.ENABLED));
        vt.sections = new Supplier<Map<String, List<String>>>() {
            @Override
            public Map<String, List<String>> get() {
                AbilityTooltip tip = new AbilityTooltip(d);
                tip.setTargetAction(action);
                List<String> lines = new ArrayList<String>(Actors.lines(tip));
                // Ready, its button shows how long it will take to be so again.
                Integer turns = cooling(self, action) ? null : number(button, "cooldownLabel");
                if (turns != null && turns > 0) {
                    lines.add(Loc.get("ui", turns == 1 ? "ability.cooldown_one" : "ability.cooldown", "n", turns));
                }
                return Collections.singletonMap(Parts.SUMMARY, lines);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (!button.isEnabled()) {
                    return;
                }
                Actors.click(button);
                UISelectionState s = UISelectionState.any(d.entities);
                if (s != null && s.targetMode == UISelectionState.AbilityTargetMode.MAP) {
                    then.chosen(s);
                }
            }
        };
        return vt;
    }
}
