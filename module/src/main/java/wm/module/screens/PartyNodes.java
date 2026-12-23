package wm.module.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.Job;
import com.worldwalkergames.legacy.game.campaign.model.JobResource;
import com.worldwalkergames.legacy.game.campaign.ui.PartySlot;
import com.worldwalkergames.legacy.game.campaign.ui.SlotsDialog;
import com.worldwalkergames.legacy.game.common.ui.EntityTooltip;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;
import wm.module.world.Units;

/**
 * Choosing who goes: each hero is a toggle, in the party or out of it, with
 * the way there and the pace of work the game writes beside them; then the
 * party as it stands in one line, and the rest of the dialog as laid out.
 */
final class PartyNodes {
    private PartyNodes() {
    }

    /** The pieces of the dialog read here, for the layout reader to leave. */
    static List<Actor> pieces(SlotsDialog p) {
        List<Actor> out = new ArrayList<Actor>();
        Array<PartySlot> slots = Game.field(p, SlotsDialog.class, "slotWidgets");
        for (int i = 0; i < slots.size; i++) {
            out.add(slots.get(i));
        }
        out.add(Game.<Actor>field(p, SlotsDialog.class, "rosterHolder"));
        return out;
    }

    static void emit(GraphBuilder b, SlotsDialog p) {
        final LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        Actor roster = Game.field(p, SlotsDialog.class, "rosterHolder");
        for (List<Blocks.Item> row : Blocks.of(roster)) {
            for (Blocks.Item item : row) {
                if (item.actor instanceof OptionButton && ((OptionButton<?>) item.actor).getUserData() instanceof EID) {
                    Entity who = d.entities.entity((EID) ((OptionButton<?>) item.actor).getUserData());
                    b.addItem(ControlId.structural(CompositeKey.of("roster", who.id.toString())),
                            hero(d, (OptionButton<?>) item.actor, who));
                }
            }
        }
        final Array<PartySlot> slots = Game.field(p, SlotsDialog.class, "slotWidgets");
        b.addLabel(ControlId.structural("party"), new Supplier<String>() {
            @Override
            public String get() {
                List<String> in = new ArrayList<String>();
                for (int i = 0; i < slots.size; i++) {
                    if (slots.get(i).entity != null) {
                        in.add(Units.name(d, slots.get(i).entity));
                    }
                }
                String count = Loc.get("ui", "party.count", "n", in.size(), "max", slots.size);
                return in.isEmpty() ? count : count + " " + Actors.join(in);
            }
        });
    }

    private static NodeVtable hero(final LegacyViewDependencies d, final OptionButton<?> button, final Entity who) {
        NodeVtable vt = ActorNodes.control(button, Actors.joined(button));
        vt.controlType = ControlTypes.TOGGLE;
        Supplier<String> in = new Supplier<String>() {
            @Override
            public String get() {
                return Loc.get("ui", button.isChecked() ? "state.checked" : "state.unchecked");
            }
        };
        vt.stateText = in;
        List<NodeAnnouncement> parts = new ArrayList<NodeAnnouncement>(vt.announcements);
        parts.add(1, NodeAnnouncement.kinded(in, AnnouncementKinds.VALUE));
        EID at = JobResource.assignment(d.entities, who.id);
        final Job job = at == null ? null : Job.any(d.entities, at);
        if (job != null) {
            parts.add(ActorNodes.part(Actors.clean(d.gameStrings.getJobCurrentTask(d.entities, job.effect,
                    job.choices)), AnnouncementKinds.STATE));
        }
        vt.announcements = parts;
        vt.subject = who;
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Units.tooltip(d, who, EntityTooltip.Mode.overland);
            }
        };
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                d.popUpManager.pushFront(new CharacterSheetPopup(d, who, null, CharacterSheetPopup.Mode.inGame),
                        false);
            }
        };
        return vt;
    }
}
