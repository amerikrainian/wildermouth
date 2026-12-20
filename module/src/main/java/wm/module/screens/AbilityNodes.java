package wm.module.screens;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.PotentialAction;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.AbilityBar;
import com.worldwalkergames.legacy.game.common.ui.AbilityButton;
import com.worldwalkergames.legacy.game.common.ui.AbilityTooltip;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.Role;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;

/** The ability bar, of a hero in a mission or a place on the map: the same widget, read from its actions. */
final class AbilityNodes {
    static final Object STOP = "abilities";

    /** After the player picks an ability: where it wants its target, if it does. */
    interface Chosen {
        void chosen(UISelectionState selection);
    }

    private AbilityNodes() {
    }

    /** One stop of the bar's abilities, or the note the game draws in their place. */
    static void emit(GraphBuilder b, LegacyViewDependencies d, AbilityBar bar, Chosen then) {
        if (bar == null) {
            return;
        }
        Array<AbilityButton> buttons = Game.field(bar, AbilityBar.class, "buttons");
        com.worldwalkergames.ui.NiceLabel note = Game.field(bar, AbilityBar.class, "emptyBarNote");
        String empty = note != null && note.isVisible() ? Actors.ownText(note) : null;
        if (buttons.size == 0 && empty == null) {
            return;
        }
        b.beginStop(STOP);
        for (int i = 0; i < buttons.size; i++) {
            String id = buttons.get(i).getPotentialAction().getEffectId();
            b.addItem(ControlId.structural(CompositeKey.of("ability", id, i)), node(d, buttons.get(i), then));
        }
        if (buttons.size == 0) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TEXT;
            vt.announcements = Arrays.asList(ActorNodes.part(empty, AnnouncementKinds.LABEL));
            b.addItem(ControlId.structural("ability.none"), vt);
        }
    }

    static String name(LegacyViewDependencies d, PotentialAction action) {
        return Actors.clean(d.gameStrings.abilityLongName(action.effect, d.entities, action));
    }

    private static NodeVtable node(final LegacyViewDependencies d, final AbilityButton button, final Chosen then) {
        final PotentialAction action = button.getPotentialAction();
        final Entity self = d.entities.entity(action.getFirstEntity(Role.self));
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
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
                        return self == null || action.effect.verb != Effect.Verb.ATTACK ? null : Actors.clean(
                                d.gameStrings.getAttackStats(d.entities, self, action.effect, null, false));
                    }
                }, AnnouncementKinds.VALUE),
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
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                AbilityTooltip tip = new AbilityTooltip(d);
                tip.setTargetAction(action);
                return Actors.lines(tip);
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
