package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.CampaignResources;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.generation.ItemCostCalculator;
import com.worldwalkergames.legacy.ui.Screen;
import com.worldwalkergames.legacy.ui.comics.ComicClickthrough;
import com.worldwalkergames.legacy.ui.interval.IntervalChoicesPanel;
import com.worldwalkergames.legacy.ui.interval.IntervalLaborsPanel;
import com.worldwalkergames.legacy.ui.interval.IntervalScreen;
import com.worldwalkergames.legacy.ui.interval.IntervalTidingsPanel;

import wm.core.buffers.EventLog;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.Game;
import wm.module.world.Units;

/**
 * Between two chapters: the years' tidings as comics, a hero's change to
 * accept or refuse, the workshop, and the pages of figures, read as laid out.
 * The workshop is a grid, a hero a row and a slot a column; picking a slot
 * lists what could fill it, and moving through those shows each one's numbers
 * and cost.
 */
public final class IntervalNodes extends AccessScreen {
    private final GraphNavigator nav;
    private final Comics.Reader reader;

    public IntervalNodes(GraphNavigator nav, EventLog events) {
        this.nav = nav;
        this.reader = new Comics.Reader(nav, events);
    }

    private static Actor display() {
        Object content = Game.content();
        return content instanceof IntervalScreen
                ? Game.<Actor>field(content, IntervalScreen.class, "intervalDisplay") : null;
    }

    @Override
    public String key() {
        return "interval";
    }

    @Override
    public boolean isActive() {
        return display() != null;
    }

    // Each page is a visit of its own.
    @Override
    public Object occasion() {
        return screenName();
    }

    @Override
    public boolean waitsBeneath() {
        return true;
    }

    @Override
    public int layer() {
        return 1;
    }

    /** What the top bar says: the chapter done, and the page. */
    @Override
    public String screenName() {
        List<String> title = new ArrayList<String>();
        for (List<Blocks.Item> row : rest(display())) {
            if (row.get(0).control) {
                break;
            }
            title.add(row.get(0).text);
            if (title.size() == 2) {
                break;
            }
        }
        return title.isEmpty() ? null : Actors.join(title);
    }

    private static <T extends Actor> T find(Actor in, Class<T> kind) {
        if (kind.isInstance(in)) {
            return kind.cast(in);
        }
        if (in instanceof Group) {
            for (Actor child : ((Group) in).getChildren().toArray()) {
                T found = find(child, kind);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static List<Actor> panels(Actor display) {
        List<Actor> out = new ArrayList<Actor>();
        for (Class<? extends Actor> kind : Arrays.<Class<? extends Actor>>asList(IntervalTidingsPanel.class,
                IntervalChoicesPanel.class, IntervalLaborsPanel.class)) {
            Actor found = find(display, kind);
            if (found != null) {
                out.add(found);
            }
        }
        return out;
    }

    // Everything but the page that has a reader of its own.
    private static List<List<Blocks.Item>> rest(Actor display) {
        return Blocks.of(display, panels(display));
    }

    @Override
    public void build(GraphBuilder b) {
        Actor display = display();
        LegacyViewDependencies d = Game.field(Game.content(), Screen.class, "dependencies");
        List<List<Blocks.Item>> rows = rest(display);
        String title = screenName();
        while (rows.size() > 1 && !rows.get(0).get(0).control && title != null
                && title.contains(rows.get(0).get(0).text)) {
            rows.remove(0);
        }
        for (Actor panel : panels(display)) {
            if (panel instanceof IntervalLaborsPanel) {
                labors(b, d, (IntervalLaborsPanel) panel);
            } else {
                comic(b, d, panel);
            }
        }
        b.beginStop("page");
        new ActorNodes(b, "page").emit(rows);
    }

    private void comic(GraphBuilder b, LegacyViewDependencies d, Actor panel) {
        ComicClickthrough comic = find(panel, ComicClickthrough.class);
        if (comic != null) {
            b.beginStop("comic");
            reader.emit(b, comic, d, new Runnable() {
                @Override
                public void run() {
                    com.worldwalkergames.legacy.game.mission.InputActionBus bus = Game.field(Game.content(),
                            IntervalScreen.class, "actionBus");
                    bus.dispatch(com.worldwalkergames.legacy.options.Keymap.Actions.comics_nextPanel);
                }
            });
        }
        b.beginStop("controls");
        new ActorNodes(b, "controls").emit(comic == null ? Blocks.of(panel)
                : Blocks.of(panel, Arrays.<Actor>asList(comic)));
    }

    // ---- the workshop ----

    private static <T> T of(IntervalLaborsPanel p, String name) {
        return Game.<T>field(p, IntervalLaborsPanel.class, name);
    }

    private static <T> T slot(Object heroSlot, String name) {
        return Game.<T>field(heroSlot, heroSlot.getClass(), name);
    }

    private void labors(GraphBuilder b, final LegacyViewDependencies d, final IntervalLaborsPanel p) {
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
                b.startRow();
            }
            Integer column = slot(at, "heroSlotNumber");
            b.addItem(ControlId.structural(CompositeKey.of("slot", hero.toString(), column)),
                    heroSlot(d, button, column, IntervalNodes.<com.worldwalkergames.legacy.game.model.item.Item>slot(
                            at, "item")));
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
            nodes.emit(IntervalNodes.<Actor>of(p, part));
        }
        b.beginStop("resources");
        new ActorNodes(b, "resources").emit(IntervalNodes.<Actor>of(p, "resourceTable"));
    }

    private NodeVtable heroSlot(final LegacyViewDependencies d, final OptionButton<?> button, int column,
            com.worldwalkergames.legacy.game.model.item.Item item) {
        List<String> said = new ArrayList<String>();
        said.add(Loc.get("ui", "labors.slot" + column));
        if (item == null) {
            said.add(Actors.clean(d.gameStrings.ui("characterSheet.gearNone")));
        } else {
            said.add(Actors.clean(d.gameStrings.bestName(d.entities, item)));
            said.add(Actors.clean(d.gameStrings.itemTier(item)));
        }
        NodeVtable vt = ActorNodes.control(button, Actors.join(said));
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
                return button.isChecked() ? Blocks.lines(IntervalNodes.<Actor>of(p, "detailsColumn"))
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

    // "2 Hides, 1 Ingot", and whether the company can pay it.
    private static String cost(LegacyViewDependencies d, IntervalLaborsPanel p, String id) {
        com.worldwalkergames.legacy.game.model.item.Item old = of(p, "oldItem");
        if (old != null && id.equals(old.itemId)) {
            return Loc.get("ui", "labors.owned");
        }
        ItemCostCalculator costs = of(p, "itemCostCalculator");
        Array<ItemCostCalculator.Cost> list = costs.costToCraft(id, old);
        List<String> said = new ArrayList<String>();
        boolean lacking = false;
        for (int i = 0; i < list.size; i++) {
            ItemCostCalculator.Cost cost = list.get(i);
            if (cost.amount == 0) {
                continue;
            }
            said.add(cost.amount + " " + Actors.clean(d.gameStrings.dynamic(cost.amount == 1
                    ? cost.resourceType.singularKey : cost.resourceType.pluralKey)));
            lacking |= CampaignResources.in(d.entities).value(cost.resourceType) < cost.amount;
        }
        if (lacking) {
            said.add(Loc.get("ui", "labors.short"));
        }
        return said.isEmpty() ? Loc.get("ui", "labors.free") : Actors.join(said);
    }
}
