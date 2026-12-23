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
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.browse.LegacyBrowserScreen;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.campaign.ui.EntityCoin;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.server.context.LegacyEntity.Usage;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;
import com.worldwalkergames.legacy.ui.menu.AbilitySelectionTable.SlotStack;
import com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog;
import com.worldwalkergames.legacy.ui.menu.LegacyViewDialog;
import com.worldwalkergames.legacy.ui.PopUp;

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
        vt.subject = hero;
        b.addItem(ControlId.structural(CompositeKey.of("hero", hero.id.toString())), vt);
    }

    // ---- the legacy itself: its heroes standing about, and the list of them ----

    static String title(LegacyViewDependencies d) {
        return Actors.clean(d.gameStrings.ui("legacySelect.title.legacyBrowser"));
    }

    /** "Renroth Gond, bronzehorn hunter, Local Legend", and whether new games leave them out. */
    private static String standing(LegacyViewDependencies d, Entity hero) {
        List<String> parts = new ArrayList<String>();
        parts.add(name(hero));
        parts.add(tier(d, hero, tier(hero)));
        if (d.dataContext.getPlayerLegacy(d.context.account.player()).getEntityUsage(hero.id) == Usage.background) {
            parts.add(Actors.clean(d.gameStrings.ui("legacyBrowser.playability.nonplayable")));
        }
        while (parts.remove(null)) {
            continue;
        }
        return Actors.join(parts);
    }

    private static void sort(List<Entity> heroes) {
        java.util.Collections.sort(heroes, new java.util.Comparator<Entity>() {
            @Override
            public int compare(Entity a, Entity b) {
                return tier(a) != tier(b) ? tier(b) - tier(a)
                        : String.valueOf(Status.of(a).name).compareTo(String.valueOf(Status.of(b).name));
            }
        });
    }

    /**
     * The game shows a glade with the heroes in it, those the filters let
     * through; a click on one opens its sheet. Here they are a list.
     */
    static void browser(GraphBuilder b, final LegacyBrowserScreen screen, Actor root) {
        final LegacyViewDependencies d = Game.field(screen, com.worldwalkergames.legacy.ui.Screen.class,
                "dependencies");
        Array<Entity> there = Game.field(screen, LegacyBrowserScreen.class, "individuals");
        List<Entity> heroes = new ArrayList<Entity>();
        for (int i = 0; there != null && i < there.size; i++) {
            if (Status.any(there.get(i)) != null) {
                heroes.add(there.get(i));
            }
        }
        sort(heroes);
        b.beginStop("heroes");
        for (final Entity hero : heroes) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.BUTTON;
            vt.announcements = Arrays.asList(ActorNodes.part(standing(d, hero), AnnouncementKinds.LABEL));
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    UISelectionState.in(d.entities).selectEntity(hero.id); // as a click on them does
                }
            };
            vt.onSecondary = vt.onActivate;
            vt.subject = hero;
            b.addItem(ControlId.structural(CompositeKey.of("hero", hero.id.toString())), vt);
        }
        if (heroes.isEmpty()) {
            b.addLabel(ControlId.structural("none"), new Supplier<String>() {
                @Override
                public String get() {
                    return Loc.get("ui", "legacy.none");
                }
            });
        }
        b.beginStop("page");
        List<List<Blocks.Item>> rows = Blocks.of(root);
        if (!rows.isEmpty()) {
            rows.add(rows.remove(0)); // Back, drawn in the far corner
        }
        new ActorNodes(b, "page").emit(rows);
    }

    /**
     * The search and the heroes, landing on one shows it, whether new games may
     * have it beside it. Then what it was at the end of each campaign, with
     * whom, and as it would be recruited.
     */
    static boolean emit(GraphBuilder b, final LegacyViewDialog p) {
        final LegacyViewDependencies d = Game.field(p, LegacyViewDialog.class, "parentDependencies");
        final LegacyViewDependencies own = Game.field(p, PopUp.class, "dependencies");
        Array<Object> list = Game.field(p, LegacyViewDialog.class, "list");
        Array<SlotStack> cards = Game.field(p, LegacyViewDialog.class, "heroList");
        Group panel = Game.field(p, LegacyViewDialog.class, "selectedPanel");
        if (d == null || own == null || list == null || cards == null || panel == null || cards.size < list.size) {
            return false;
        }
        b.beginStop("heroes");
        TextField search = IntervalNodes.find(p.getDisplay(), TextField.class);
        if (search != null) {
            b.addItem(ControlId.structural("search"),
                    ActorNodes.control(search, Actors.clean(search.getMessageText())));
        }
        for (int i = cards.size - list.size; i < cards.size; i++) {
            final SlotStack card = cards.get(i);
            if (!card.isVisible() || card.entity == null) {
                continue; // the search leaves it out
            }
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.CHOICE;
            vt.announcements = Arrays.asList(ActorNodes.part(standing(d, card.entity), AnnouncementKinds.LABEL));
            vt.selected = new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                    return card.isSelected;
                }
            };
            final Runnable sheet = new Runnable() {
                @Override
                public void run() {
                    own.popUpManager.pushFront(new CharacterSheetPopup(d, card.entity, null,
                            CharacterSheetPopup.Mode.legacy, true), true);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    Actor face = face(card);
                    if (card.isSelected) {
                        sheet.run();
                    } else if (face != null) {
                        Actors.click(face);
                    }
                }
            };
            vt.onSecondary = sheet;
            b.startRow();
            vt.subject = card.entity;
            b.addItem(ControlId.structural(CompositeKey.of("hero", card.entity.id.toString())), vt);
            if (card.playableCheckBox != null) {
                b.addItem(ControlId.structural(CompositeKey.of("playable", card.entity.id.toString())),
                        ActorNodes.control(card.playableCheckBox, Actors.joined(card.playableCheckBox)));
            }
            b.endRow();
        }
        b.beginStop("page");
        ActorNodes nodes = new ActorNodes(b, "page");
        List<SlotStack> shown = new ArrayList<SlotStack>();
        cards(panel, shown);
        b.pushContext(Actors.clean(d.gameStrings.ui("legacyBrowser.history")));
        for (int i = 0; i < shown.size() - 1; i++) {
            campaign(b, shown.get(i), i, nodes);
        }
        b.popContext();
        Actor recruit = shown.isEmpty() ? null : face(shown.get(shown.size() - 1));
        if (recruit != null) {
            NodeVtable vt = sheet(recruit, Loc.get("ui", "legacy.recruit"),
                    Actors.clean(d.gameStrings.ui("legacyBrowser.recruit.tooltip")));
            vt.subject = shown.get(shown.size() - 1).entity;
            b.addItem(ControlId.structural("recruit"), vt);
        }
        Actor done = Game.field(p, LegacyViewDialog.class, "confirmButton");
        if (done != null) {
            nodes.emit(done);
        }
        return true;
    }

    // The company, the campaign and the day, opening the hero as they were; then the others of it, to the right.
    private static void campaign(GraphBuilder b, SlotStack card, int n, ActorNodes nodes) {
        List<String> what = new ArrayList<String>();
        List<Actor> others = new ArrayList<Actor>();
        for (Actor beside : card.getParent().getChildren().toArray()) {
            for (Actor part : beside instanceof Group && beside != card ? ((Group) beside).getChildren().toArray()
                    : new Actor[0]) {
                String text = Actors.ownText(part);
                if (text != null) {
                    what.add(text);
                } else if (part instanceof Group) {
                    for (Actor coin : ((Group) part).getChildren().toArray()) {
                        if (coin instanceof EntityCoin) {
                            others.add(coin);
                        }
                    }
                }
            }
        }
        Actor face = face(card);
        if (face == null) {
            return;
        }
        b.startRow();
        NodeVtable then = sheet(face, what.isEmpty() ? name(card.entity) : Actors.join(what), null);
        then.subject = card.entity;
        b.addItem(ControlId.structural(CompositeKey.of("campaign", n)), then);
        for (int i = 0; i < others.size(); i++) {
            b.addItem(ControlId.structural(CompositeKey.of("other", n, i)), ActorNodes.control(others.get(i),
                    ActorNodes.portrait((EntityCoin) others.get(i))));
        }
        b.endRow();
    }

    // The game's tip on a card says what version of the hero it is, where it says anything of use.
    private static NodeVtable sheet(final Actor face, String label, final String tip) {
        NodeVtable vt = ActorNodes.control(face, label);
        vt.selected = null;
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return tip != null ? Arrays.asList(tip) : Actors.tooltip(face.getParent().getParent());
            }
        };
        return vt;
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
