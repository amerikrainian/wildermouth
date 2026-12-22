package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;
import com.worldwalkergames.legacy.ui.menu.AbilitySelectionTable.SlotStack;
import com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.module.Game;

/**
 * Heroes of the player's legacy, drawn as cards: a picture to click, the name
 * over it. And the choice of the one to promote after a campaign is won.
 */
final class LegacyNodes {
    private static final ControlId PROMOTE = ControlId.structural("promote");

    private LegacyNodes() {
    }

    /** The part of a card that takes the click: its background. */
    static Actor face(SlotStack card) {
        Actor inside = card.getChildren().size == 0 ? null : card.getChildren().first();
        Actor face = inside instanceof Group && ((Group) inside).getChildren().size > 0
                ? ((Group) inside).getChildren().first() : null;
        return face instanceof Image ? face : null;
    }

    /** The card a picture is the face of, or null. */
    static SlotStack card(Actor face) {
        Actor card = face.getParent() == null ? null : face.getParent().getParent();
        return card instanceof SlotStack && face(((SlotStack) card)) == face ? (SlotStack) card : null;
    }

    /** "Arthtia Stanfire, bloodhorn mystic". */
    static String name(Entity hero) {
        LegacyViewDependencies d = Game.root();
        Status s = Status.any(hero);
        if (d == null || s == null) {
            return null;
        }
        List<String> parts = new ArrayList<String>();
        parts.add(Actors.clean(s.name));
        parts.add(Actors.clean(d.gameStrings.occupation(s, false, 0)));
        while (parts.remove(null)) {
            continue;
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private static int tier(Entity hero) {
        Status s = Status.any(hero);
        return s == null || !s.hasAspect("legacyTier") ? 0 : (int) s.getAspectInstance("legacyTier").value;
    }

    private static String tier(LegacyViewDependencies d, Entity hero, int tier) {
        return Actors.clean(d.gameStrings.processTags(d.gameStrings.ui("legacyTier." + Math.min(tier, 4)), d.entities,
                RoleMap.with(Role.self, hero.id)));
    }

    /** Drawn side by side over the dialog: 0, its title; 1, how many more could be promoted, and for what. */
    static String header(LegacyPromoteDialog p, int which) {
        Label title = IntervalNodes.find(p.getDisplay(), Label.class);
        Array<Actor> beside = title == null || title.getParent() == null ? null : title.getParent().getChildren();
        Actor at = beside == null || beside.size <= which ? null : beside.get(which);
        return at instanceof Label ? Actors.clean(((Label) at).getText().toString()) : null;
    }

    /**
     * How many more could be promoted; the heroes, a line each, landing on one shows it: the tier it would go
     * from and to, or why it cannot; Enter goes on to the button that promotes
     * it, Backspace opens its sheet. Then what promoting means, the sheet the
     * legacy has already, and the answers.
     */
    static boolean emit(GraphBuilder b, LegacyPromoteDialog p, final GraphNavigator nav) {
        LegacyViewDependencies d = Game.field(p, LegacyPromoteDialog.class, "campaignDependencies");
        Array<Object> can = Game.field(p, LegacyPromoteDialog.class, "list");
        Array<Object> cannot = Game.field(p, LegacyPromoteDialog.class, "cannotPromoteList");
        Array<SlotStack> cards = Game.field(p, LegacyPromoteDialog.class, "heroList");
        Group panel = Game.field(p, LegacyPromoteDialog.class, "selectedPanel");
        if (d == null || can == null || cannot == null || cards == null || panel == null
                || cards.size < can.size + cannot.size) {
            return false;
        }
        // Built again, the dialog adds its cards to those it had.
        int from = cards.size - can.size - cannot.size;
        b.beginStop("heroes");
        final String more = header(p, 1);
        if (more != null) {
            b.addLabel(ControlId.structural("more"), new Supplier<String>() {
                @Override
                public String get() {
                    return more;
                }
            });
        }
        for (int i = 0; i < can.size; i++) {
            Object box = can.get(i);
            Entity hero = Game.field(box, box.getClass(), "promoted");
            Entity was = Game.field(box, box.getClass(), "original");
            int tier = tier(was);
            hero(b, d, cards.get(from + i), hero, tier >= 4 ? tier(d, hero, tier) : tier(d, hero, tier) + " "
                    + Loc.get("ui", "label.becomes") + " " + tier(d, hero, tier + 1), true, nav);
        }
        if (cannot.size > 0) {
            b.pushContext(Actors.clean(d.gameStrings.ui("legacyPromote.cantPromote")));
            for (int i = 0; i < cannot.size; i++) {
                Object box = cannot.get(i);
                Array<String> errors = Game.field(box, box.getClass(), "errors");
                List<String> why = new ArrayList<String>();
                for (int e = 0; errors != null && e < errors.size; e++) {
                    why.add(Actors.clean(errors.get(e)));
                }
                hero(b, d, cards.get(from + can.size + i), Game.<Entity>field(box, box.getClass(), "promoted"),
                        why.isEmpty() ? null : Actors.join(why), false, nav);
            }
            b.popContext();
        }
        b.beginStop("page");
        ActorNodes nodes = new ActorNodes(b, "page");
        for (List<Blocks.Item> row : Blocks.of(panel)) {
            if (row.size() == 1 && row.get(0).actor instanceof com.worldwalkergames.legacy.ui.component.FancyText) {
                nodes.emit(java.util.Collections.singletonList(row));
                break; // why one cannot be is told with the hero
            }
        }
        // Two pictures stand for one who can be promoted: as the legacy has them already, and as they are now.
        List<SlotStack> sheets = new ArrayList<SlotStack>();
        cards(panel, sheets);
        Actor before = sheets.size() < 2 ? null : face(sheets.get(0));
        if (before != null) {
            b.addItem(ControlId.structural("before"), ActorNodes.control(before, Loc.get("ui", "legacy.before")));
        }
        // Named for the hero it would take: which one is chosen shows only as a colour.
        Actor promote = Game.field(p, LegacyPromoteDialog.class, "confirmButton");
        Object chosen = Game.field(p, LegacyPromoteDialog.class, "selected");
        Status who = chosen == null ? null
                : Status.any(Game.<Entity>field(chosen, chosen.getClass(), "promoted"));
        if (promote != null) {
            String label = Actors.joined(promote);
            b.addItem(PROMOTE, ActorNodes.control(promote, who == null ? label
                    : Loc.get("ui", "legacy.promote", "promote", label, "who", Actors.clean(who.name))));
        }
        Actor skip = Game.field(p, LegacyPromoteDialog.class, "cancelButton");
        if (skip != null) {
            nodes.emit(skip);
        }
        return true;
    }

    private static void hero(GraphBuilder b, final LegacyViewDependencies d, final SlotStack card, final Entity hero,
            String what, final boolean promotable, final GraphNavigator nav) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.CHOICE;
        vt.announcements = Arrays.asList(ActorNodes.part(name(hero), AnnouncementKinds.LABEL),
                ActorNodes.part(what, AnnouncementKinds.VALUE));
        vt.selected = new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return card.isSelected;
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                Actor face = face(card);
                if (card.isSelected) {
                    if (promotable) {
                        nav.focusNode(PROMOTE, true);
                    }
                } else if (face != null) {
                    Actors.click(face);
                }
            }
        };
        // The hero as they are now: what promoting would keep.
        vt.onSecondary = new Runnable() {
            @Override
            public void run() {
                d.popUpManager.pushFront(
                        new CharacterSheetPopup(d, hero, null, CharacterSheetPopup.Mode.inGame, false), true);
            }
        };
        b.addItem(ControlId.structural(CompositeKey.of("hero", hero.id.toString())), vt);
    }

    private static void cards(Group in, List<SlotStack> out) {
        for (Actor child : in.getChildren().toArray()) {
            if (child instanceof SlotStack) {
                out.add((SlotStack) child);
            } else if (child instanceof Group) {
                cards((Group) child, out);
            }
        }
    }
}
