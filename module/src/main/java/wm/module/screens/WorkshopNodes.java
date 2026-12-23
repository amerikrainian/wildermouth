package wm.module.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.CampaignResources;
import com.worldwalkergames.legacy.game.campaign.model.ResourceType;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.generation.ItemCostCalculator;
import com.worldwalkergames.legacy.ui.interval.IntervalLaborsPanel;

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
import wm.module.world.Units;

/**
 * The workshop, between chapters and at a town's Craft Item: a grid, a hero a
 * row and a slot a column; picking a slot lists what could fill it, and moving
 * through those shows each one's numbers and cost.
 */
final class WorkshopNodes {
    private final GraphNavigator nav;

    WorkshopNodes(GraphNavigator nav) {
        this.nav = nav;
    }

    private static <T> T of(IntervalLaborsPanel p, String name) {
        return Game.<T>field(p, IntervalLaborsPanel.class, name);
    }

    private static <T> T slot(Object heroSlot, String name) {
        return Game.<T>field(heroSlot, heroSlot.getClass(), name);
    }

    void emit(GraphBuilder b, final LegacyViewDependencies d, final IntervalLaborsPanel p) {
        Array<OptionButton<?>> slots = of(p, "heroSlotButtons");
        b.beginStop("heroes");
        EID row = null;
        for (int i = 0; i < slots.size; i++) {
            final OptionButton<?> button = slots.get(i);
            Object at = button.getUserData();
            EID hero = slot(at, "hero");
            if (!hero.equals(row)) {
                if (row != null) {
                    b.endRow();
                    b.popContext();
                }
                row = hero;
                b.pushContext(Units.name(d, d.entities.entity(hero)));
                b.startRow("heroes"); // Up and Down keep to the slot
            }
            Integer column = slot(at, "heroSlotNumber");
            b.addItem(ControlId.structural(CompositeKey.of("slot", hero.toString(), column)),
                    heroSlot(d, button, column, WorkshopNodes.<com.worldwalkergames.legacy.game.model.item.Item>slot(
                            at, "item"), d.entities.entity(hero)));
        }
        if (row != null) {
            b.endRow();
            b.popContext();
        }

        Array<OptionButton<?>> items = of(p, "itemButtons");
        if (items.size > 0) {
            b.beginStop("items");
            b.pushContext(Actors.clean(d.gameStrings.ui("intervalLabors.replaceWith")));
            for (int i = 0; i < items.size; i++) {
                String id = (String) items.get(i).getUserData();
                b.addItem(ControlId.structural(CompositeKey.of("item", id)), item(d, p, items.get(i), id));
            }
            b.popContext();
        }

        b.beginStop("details");
        ActorNodes nodes = new ActorNodes(b, "details");
        for (String part : new String[] {"detailsColumn", "costHeader", "costsTable", "craftWarning",
                "craftButton"}) {
            nodes.emit(WorkshopNodes.<Actor>of(p, part));
        }
        b.beginStop("resources");
        new ActorNodes(b, "resources").emit(WorkshopNodes.<Actor>of(p, "resourceTable"));
    }

    private NodeVtable heroSlot(final LegacyViewDependencies d, final OptionButton<?> button, int column,
            com.worldwalkergames.legacy.game.model.item.Item item, com.worldwalkergames.engine.Entity hero) {
        List<String> said = new ArrayList<String>();
        said.add(Loc.get("ui", "labors.slot" + column));
        if (item == null) {
            said.add(Actors.clean(d.gameStrings.ui("characterSheet.gearNone")));
        } else {
            said.add(Actors.clean(d.gameStrings.bestName(d.entities, item)));
            said.add(Actors.clean(d.gameStrings.itemTier(item)));
        }
        NodeVtable vt = ActorNodes.control(button, Actors.join(said));
        vt.subject = item != null ? item : hero;
        vt.controlType = ControlTypes.BUTTON;
        vt.selected = checked(button);
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (!Actors.isDisabled(button)) {
                    Actors.click(button);
                    nav.focusStop("items");
                }
            }
        };
        return vt;
    }

    // Whose slot is picked: what is offered for it is shown in their colours.
    private static com.worldwalkergames.engine.Entity hero(LegacyViewDependencies d, IntervalLaborsPanel p) {
        Array<OptionButton<?>> slots = of(p, "heroSlotButtons");
        for (int i = 0; i < slots.size; i++) {
            if (slots.get(i).isChecked()) {
                return d.entities.entity(WorkshopNodes.<EID>slot(slots.get(i).getUserData(), "hero"));
            }
        }
        return null;
    }

    private static BooleanSupplier checked(final OptionButton<?> button) {
        return new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return button.isChecked();
            }
        };
    }

    // Moving onto one shows its numbers and cost, as a click does; Enter on it then makes it.
    private static NodeVtable item(final LegacyViewDependencies d, final IntervalLaborsPanel p,
            final OptionButton<?> button, final String id) {
        com.worldwalkergames.legacy.server.context.ServerDataContext.ItemDTO kind =
                d.dataContext.getItemData(d.entities).itemsById.get(id);
        String name = d.gameStrings.dynamicOptional("item." + id);
        if (name == null && kind.uniqueCategory != null) {
            name = d.gameStrings.dynamicOptional("item." + kind.uniqueCategory);
        }
        List<String> said = new ArrayList<String>();
        if (name == null) {
            // Named only once it is made: until then by its kind, as the game's headings have it.
            name = d.gameStrings.dynamic(kind.subCategory != null
                    ? "intervalLabors.subCategory." + kind.subCategory.name()
                    : "intervalLabors.category." + kind.category.name());
        }
        said.add(Actors.clean(name));
        if (kind.element != null) {
            said.add(Actors.clean(d.gameStrings.ui("element." + kind.element.name())));
        }
        said.add(Actors.clean(d.gameStrings.ui("characterSheet.gearTier", "" + kind.tier)));
        NodeVtable vt = ActorNodes.control(button, Actors.join(said));
        vt.subject = new Looks.Kind(id, hero(d, p));
        vt.controlType = ControlTypes.CHOICE;
        vt.selected = checked(button);
        List<NodeAnnouncement> parts = new ArrayList<NodeAnnouncement>(vt.announcements);
        parts.add(1, NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return cost(d, p, id);
            }
        }, AnnouncementKinds.VALUE));
        vt.announcements = parts;
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return button.isChecked() ? Blocks.lines(WorkshopNodes.<Actor>of(p, "detailsColumn"))
                        : Actors.tooltip(button);
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                Actor craft = of(p, "craftButton");
                if (!button.isChecked()) {
                    if (!Actors.isDisabled(button)) {
                        Actors.click(button);
                    }
                } else if (!Actors.isDisabled(craft)) {
                    Actors.click(craft);
                }
            }
        };
        return vt;
    }

    // "2 Hides, 1 Ingot", and whether the company can pay it: a Legacy Point makes up for each one missing.
    private static String cost(LegacyViewDependencies d, IntervalLaborsPanel p, String id) {
        com.worldwalkergames.legacy.game.model.item.Item old = of(p, "oldItem");
        if (old != null && id.equals(old.itemId)) {
            return Loc.get("ui", "labors.owned");
        }
        ItemCostCalculator costs = of(p, "itemCostCalculator");
        Array<ItemCostCalculator.Cost> list = costs.costToCraft(id, old);
        List<String> said = new ArrayList<String>();
        CampaignResources owned = CampaignResources.in(d.entities);
        int missing = 0;
        for (int i = 0; i < list.size; i++) {
            ItemCostCalculator.Cost cost = list.get(i);
            if (cost.amount == 0) {
                continue;
            }
            said.add(cost.amount + " " + Actors.clean(d.gameStrings.dynamic(cost.amount == 1
                    ? cost.resourceType.singularKey : cost.resourceType.pluralKey)));
            missing += Math.max(0, cost.amount - owned.value(cost.resourceType));
        }
        if (missing > owned.value(ResourceType.legacyPoints)) {
            said.add(Loc.get("ui", "labors.short"));
        } else if (missing > 0) {
            said.add(Loc.get("ui", missing == 1 ? "labors.trade_one" : "labors.trade", "n", missing));
        }
        return said.isEmpty() ? Loc.get("ui", "labors.free") : Actors.join(said);
    }
}
