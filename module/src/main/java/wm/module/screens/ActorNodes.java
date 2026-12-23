package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.Selection;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.campaign.model.PromotionAbilityChoice;
import com.worldwalkergames.legacy.game.campaign.ui.EntityCoin;
import com.worldwalkergames.legacy.game.generation.HumanSkin;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.EffectTrigger;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl;
import com.worldwalkergames.legacy.ui.component.ColorPickerDropdown;
import com.worldwalkergames.legacy.ui.component.ExactSlider;
import com.worldwalkergames.legacy.ui.component.FilteredDropdown;
import com.worldwalkergames.legacy.ui.component.SwatchGridDropdown;
import com.worldwalkergames.legacy.ui.detail.DetailsPanel;
import com.worldwalkergames.legacy.ui.menu.PromotionAbilityChoicePopup.AbilityChoiceButton;
import com.worldwalkergames.legacy.ui.menu.AbilitySelectionTable;
import com.worldwalkergames.legacy.ui.menu.PromotionAbilityChoicePopup;
import com.worldwalkergames.ui.AutoSwapDrawable;
import com.worldwalkergames.ui.CustomImageButton;
import com.worldwalkergames.ui.Dropdown;
import com.worldwalkergames.ui.FancyImageButton;
import com.worldwalkergames.ui.FancyImageDrawable;
import com.worldwalkergames.ui.NiceButtonBase;
import com.worldwalkergames.ui.NiceCheckBox;

import wm.contracts.WmLog;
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

/** The game's UI as nodes: what {@link Blocks} reads, each widget under its role. */
final class ActorNodes {
    private final GraphBuilder b;
    private final Object scope;
    private final Map<Object, Integer> seen = new HashMap<Object, Integer>();

    /** scope keys the nodes: two panels with a "Close" each stay two. */
    ActorNodes(GraphBuilder b, Object scope) {
        this.b = b;
        this.scope = scope;
    }

    private Object subject;

    /** What these controls are about, for those that draw nothing themselves. */
    ActorNodes about(Object what) {
        subject = what;
        return this;
    }

    void emit(Actor root) {
        emit(Blocks.of(root));
    }

    void emit(List<List<Blocks.Item>> rows) {
        for (List<Blocks.Item> row : rows) {
            List<ControlId> ids = new ArrayList<ControlId>();
            List<NodeVtable> nodes = new ArrayList<NodeVtable>();
            boolean buttons = true;
            for (Blocks.Item item : row) {
                String name = name(item);
                NodeVtable vt = node(item, name);
                vt.subject = subject != null ? subject : vt.subject;
                ids.add(id(item.actor, name));
                nodes.add(vt);
                buttons &= vt.controlType == ControlTypes.BUTTON;
            }
            // Buttons alone are a list, however the game lines them up; a row is for a thing and its controls.
            boolean sideBySide = row.size() > 1 && !buttons && !holdsField(row);
            if (sideBySide) {
                b.startRow();
            }
            for (int i = 0; i < nodes.size(); i++) {
                b.addItem(ids.get(i), nodes.get(i));
            }
            if (sideBySide) {
                b.endRow();
            }
        }
    }

    // Left and Right are the caret's in a field, so nothing could be reached beside one.
    private static boolean holdsField(List<Blocks.Item> row) {
        for (Blocks.Item item : row) {
            if (item.actor instanceof TextField) {
                return true;
            }
        }
        return false;
    }

    // Run after a choice of a list is activated: what it chose is shown beside it.
    private Runnable chosen;

    /** After Enter on a choice of the list: to where the choice is shown. */
    ActorNodes thenGo(Runnable to) {
        chosen = to;
        return this;
    }

    void emit(Blocks.Item item) {
        String name = name(item);
        NodeVtable vt = node(item, name);
        vt.subject = subject != null ? subject : vt.subject;
        if (chosen != null && vt.controlType == ControlTypes.CHOICE && vt.onActivate != null && vt.selected != null) {
            // Landing on a choice opens it; Enter on the one open goes on to what it shows.
            final Runnable click = vt.onActivate;
            final Runnable then = chosen;
            final java.util.function.BooleanSupplier open = vt.selected;
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    if (open.getAsBoolean()) {
                        then.run();
                    } else {
                        click.run();
                    }
                }
            };
        }
        b.addItem(id(item.actor, name), vt);
    }

    private static NodeVtable node(Blocks.Item item, String name) {
        return item.control ? control(item.actor, name) : line(item);
    }

    private ControlId id(Actor a, String name) {
        Object base = CompositeKey.of(scope, a.getClass().getName(), name);
        Integer n = seen.get(base);
        seen.put(base, n == null ? 1 : n + 1);
        return ControlId.referenced(a, CompositeKey.of(base, n == null ? 0 : n));
    }

    private static NodeVtable line(final Blocks.Item item) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.announcements = Arrays.asList(part(item.text, AnnouncementKinds.LABEL));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Actors.tooltip(item.actor);
            }
        };
        return vt;
    }

    static String name(Blocks.Item item) {
        if (item.text != null) {
            return item.text;
        }
        Actor a = item.actor;
        if (a instanceof TextField) {
            return Actors.clean(((TextField) a).getMessageText());
        }
        if (a instanceof EntityCoin) {
            return portrait((EntityCoin) a);
        }
        if (a instanceof PanelDisplayImpl) {
            return Comics.line(((PanelDisplayImpl) a).getPanel(),
                    Game.<LegacyViewDependencies>field(a, PanelDisplayImpl.class, "dependencies"));
        }
        String text = Actors.joined(a);
        if (text == null) {
            List<String> tip = Actors.tooltip(a);
            text = tip.isEmpty() ? picture(a) : tip.get(0);
        }
        // A name wrapped to fit its button is still one name.
        return text == null ? null : text.replace('\n', ' ');
    }

    static String portrait(EntityCoin coin) {
        Entity who = Game.field(coin, EntityCoin.class, "entity");
        LegacyViewDependencies d = Game.field(coin, EntityCoin.class, "dependencies");
        return who == null ? null : Units.name(d, who);
    }

    private static final java.util.Set<String> UNNAMED = new java.util.HashSet<String>();

    private static String image(Actor a) {
        if (a instanceof CustomImageButton) {
            // The skin names each drawable it hands out.
            Object up = Game.field(a, CustomImageButton.class, "up");
            return up instanceof BaseDrawable ? ((BaseDrawable) up).getName() : null;
        }
        if (a instanceof Image && ((Image) a).getDrawable() instanceof AutoSwapDrawable) {
            return ((AutoSwapDrawable) ((Image) a).getDrawable()).bestName();
        }
        if (a instanceof Image && ((Image) a).getDrawable() instanceof FancyImageDrawable) {
            String path = Game.field(((Image) a).getDrawable(), FancyImageDrawable.class, "imagePath");
            return path == null ? null : path.substring(path.lastIndexOf('/') + 1).replaceAll("\\.\\w+$", "");
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                String found = image(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // A button that is only a picture, by the picture's own name.
    private static String picture(Actor a) {
        String image = a instanceof FancyImageButton ? ((FancyImageButton) a).getPresenceKey() : image(a);
        if (image == null) {
            return null;
        }
        String name = image.endsWith("2x") ? image.substring(0, image.length() - 2) : image;
        String said = Loc.getOrDefault("ui", "picture." + name, null);
        if (said == null && UNNAMED.add(name)) {
            WmLog.info("picture without a name: " + name);
        }
        return said;
    }

    static NodeAnnouncement part(final String text, String kind) {
        return NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return text;
            }
        }, kind);
    }

    static NodeVtable control(final Actor a, String name) {
        final NodeVtable vt = new NodeVtable();
        vt.subject = new Supplier<Object>() {
            @Override
            public Object get() {
                return Looks.within(a);
            }
        };
        // A list with no name drawn is known by what it stands at: "All Classes, dropdown".
        boolean list = a instanceof Dropdown || a instanceof FilteredDropdown;
        final String label = name != null ? name : list ? null
                : Loc.get("ui", "unlabeled", "type", a.getClass().isAnonymousClass()
                        ? a.getClass().getSuperclass().getSimpleName() : a.getClass().getSimpleName());
        List<NodeAnnouncement> parts = new ArrayList<NodeAnnouncement>();
        final AbilityChoiceButton ability = a instanceof AbilityChoiceButton ? (AbilityChoiceButton) a : null;
        if (ability != null) {
            parts.add(part(abilityText(ability, "abilityNameLabel"), AnnouncementKinds.LABEL));
            parts.add(part(abilityText(ability, "abilityBlurbLabel"), AnnouncementKinds.LABEL).ownLine());
        } else {
            parts.add(part(label, AnnouncementKinds.LABEL));
        }
        vt.controlType = ControlTypes.BUTTON;
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                List<String> shown = new ArrayList<String>(ability != null ? granted(ability)
                        : Actors.tooltip(a));
                shown.addAll(offered(a, shown));
                shown.addAll(pane(a));
                return shown;
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (ability != null) {
                    Choices.answer();
                }
                Actors.click(a);
            }
        };
        final com.worldwalkergames.legacy.ui.menu.AbilitySelectionTable.SlotStack card = LegacyNodes.card(a);
        if (card != null) {
            vt.selected = new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                    return card.isSelected;
                }
            };
        }
        Supplier<String> value = null;
        if (a instanceof TextField) {
            value = field(vt, (TextField) a);
        } else if (a instanceof Dropdown || a instanceof FilteredDropdown) {
            value = dropdown(vt, a, label);
        } else if (a instanceof SwatchGridDropdown) {
            value = swatches(vt, (SwatchGridDropdown) a, label);
        } else if (a instanceof ColorPickerDropdown) {
            value = colours(vt, (ColorPickerDropdown) a, label);
        } else if (a instanceof Slider) {
            value = slider(vt, (Slider) a);
        } else if (a instanceof ExactSlider) {
            value = slider(vt, (ExactSlider) a);
        } else if (a instanceof NiceCheckBox) {
            vt.controlType = ControlTypes.TOGGLE;
            value = new Supplier<String>() {
                @Override
                public String get() {
                    return Loc.get("ui", ((Button) a).isChecked() ? "state.checked" : "state.unchecked");
                }
            };
            vt.stateText = value;
        } else if (isTab(a)) {
            vt.controlType = isPageTab(a) ? ControlTypes.TAB : ControlTypes.CHOICE;
            vt.selected = new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                    return ((NiceButtonBase) a).isChecked();
                }
            };
        }
        if (value != null) {
            parts.add(NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        }
        parts.add(NodeAnnouncement.kinded(new Supplier<String>() {
            @Override
            public String get() {
                return Actors.isDisabled(a) ? Loc.get("ui", "state.unavailable") : null;
            }
        }, AnnouncementKinds.ENABLED));
        String theirs = ability == null || ability.isControlling() ? null : commander(ability);
        if (theirs != null) {
            parts.add(part(Loc.get("ui", "unit.player", "who", theirs), AnnouncementKinds.ENABLED));
        }
        vt.announcements = parts;
        if (Actors.isDisabled(a) || theirs != null) {
            vt.onActivate = null; // the game ignores the click: nothing to do, so nothing said
        }
        return vt;
    }

    // The other player whose choice it is, where the hero is theirs alone.
    private static String commander(AbilityChoiceButton a) {
        PromotionAbilityChoicePopup popup = Game.field(a, AbilityChoiceButton.class, "this$0");
        LegacyViewDependencies d = Game.field(popup, PopUp.class, "dependencies");
        PromotionAbilityChoice choice = Game.field(popup, PromotionAbilityChoicePopup.class, "promotionAbilityChoice");
        Entity hero = d.entities.entity(choice.hero);
        return hero == null ? null : wm.module.world.Company.commander(d, hero);
    }

    private static String abilityText(AbilityChoiceButton a, String label) {
        return Actors.ownText(Game.<Actor>field(a, AbilityChoiceButton.class, label));
    }

    /**
     * What an ability on offer lets the hero do, "Loredump: Overload an
     * enemy's brain with knowledge", which its card only names; and what the
     * status effects in either mean.
     */
    private static List<String> granted(AbilityChoiceButton a) {
        PromotionAbilityChoicePopup popup = Game.field(a, AbilityChoiceButton.class, "this$0");
        LegacyViewDependencies d = Game.field(popup, PopUp.class, "dependencies");
        PromotionAbilityChoice choice = Game.field(popup, PromotionAbilityChoicePopup.class, "promotionAbilityChoice");
        return granted(d, d.entities, choice.hero, Game.<String>field(a, AbilityChoiceButton.class, "abilityId"),
                Actors.definitions(a), java.util.Collections.<String>emptyList());
    }

    /**
     * The same for an ability a legacy hero may come with, a box to check
     * whose own tooltip, already read, only names what it unlocks and explains
     * none of its status effects.
     */
    private static List<String> offered(Actor a, List<String> read) {
        Object ability = a instanceof NiceCheckBox ? ((NiceCheckBox<?>) a).getUserData() : null;
        Actor up = ability instanceof AspectInstance ? a.getParent() : null;
        while (up != null && !(up instanceof AbilitySelectionTable)) {
            up = up.getParent();
        }
        Entity hero = up == null ? null : Game.<Entity>field(up, AbilitySelectionTable.class, "reboot");
        if (hero == null) {
            return new ArrayList<String>();
        }
        LegacyViewDependencies d = Game.field(up, AbilitySelectionTable.class, "dependencies");
        com.worldwalkergames.engine.EntitiesCollection entities = hero.parentCollection != null ? hero.parentCollection
                : d.entities;
        String id = ((AspectInstance) ability).aspect.id;
        return granted(d, entities, hero.id, id,
                Actors.meanings(d.gameStrings.aspectBlurb(Status.of(hero), id, entities)), read);
    }

    // meant: what the status effects in the ability's own words mean; read: lines the player has already.
    private static List<String> granted(LegacyViewDependencies d, com.worldwalkergames.engine.EntitiesCollection entities,
            com.worldwalkergames.engine.EID hero, String ability, List<String> meant, List<String> read) {
        List<String> out = new ArrayList<String>();
        java.util.Set<String> meanings = new java.util.LinkedHashSet<String>(meant);
        Aspect aspect = d.dataContext.getAspectIndex().aspect(ability);
        for (Effect effect : aspect == null || aspect.effects == null ? new Effect[0] : aspect.effects) {
            if (effect == null || effect.type != EffectTrigger.ABILITY) {
                continue;
            }
            RoleMap roles = RoleMap.with(Role.self, hero);
            String raw = d.gameStrings.processTags(d.gameStrings.abilityBlurb(effect, entities, roles), entities, roles);
            String name = Actors.clean(d.gameStrings.abilityName(effect));
            String does = Actors.clean(raw);
            if (name == null || does == null || name.startsWith("**") || does.startsWith("**")) {
                continue; // the game has no words for it: a rule of its own, not something to use
            }
            if (!read.contains(does.split("\n")[0].trim())) {
                out.add(Loc.get("ui", "comic.says", "who", name, "text", does.replace('\n', ' ')));
            }
            meanings.addAll(Actors.meanings(raw));
        }
        out.addAll(meanings);
        return out;
    }

    /** A tab that turns the page, not a row of a list that fills the panel beside it. */
    static boolean isPageTab(Actor a) {
        if (!isTab(a) || ((NiceButtonBase) a).getStyle().fancyStyle != NiceButtonBase.FancyButtonStyle.lightTab) {
            return false;
        }
        // Drawn as a tab but scrolling with its list: a row of it.
        for (Actor up = a.getParent(); up != null; up = up.getParent()) {
            if (up instanceof com.badlogic.gdx.scenes.scene2d.ui.ScrollPane) {
                return false;
            }
        }
        return true;
    }

    /**
     * What the hero's sheet shows beside its list for the row chosen there, an
     * item's numbers or an ability's effects, a line each, then what its words
     * mean. Empty for any other control, and for a row not the one shown.
     */
    static List<String> pane(Actor a) {
        List<String> out = new ArrayList<String>();
        if (!isTab(a) || isPageTab(a) || !((NiceButtonBase) a).isChecked()) {
            return out;
        }
        Actor up = a.getParent();
        while (up != null && !(up instanceof DetailsPanel)) {
            up = up.getParent();
        }
        Actor right = up == null ? null : Game.<Actor>field(up, DetailsPanel.class, "right");
        if (right == null || a.isDescendantOf(right)) {
            return out;
        }
        for (List<Blocks.Item> row : Blocks.of(right)) {
            List<String> parts = new ArrayList<String>();
            for (Blocks.Item item : row) {
                if (!item.control && item.text != null) { // a button is no use here: it is on the page
                    parts.add(item.text);
                }
            }
            if (!parts.isEmpty()) {
                out.add(Actors.join(parts));
            }
        }
        out.addAll(Actors.definitions(right));
        return out;
    }

    static boolean isTab(Actor a) {
        if (!(a instanceof NiceButtonBase)) {
            return false;
        }
        NiceButtonBase.ButtonStyle style = ((NiceButtonBase) a).getStyle();
        return style != null && style.fancyStyle != null && style.fancyStyle.useTabs;
    }

    // ---- values ----

    private static Supplier<String> slider(NodeVtable vt, final Slider s) {
        Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                return number(s.getValue(), s.getMinValue(), s.getMaxValue());
            }
        };
        vt.controlType = ControlTypes.SLIDER;
        vt.onActivate = null;
        vt.stateText = value;
        vt.onAdjust = new NodeVtable.Adjust() {
            @Override
            public void adjust(int sign, boolean large) {
                if (!s.isDisabled()) {
                    float step = Math.max(s.getStepSize(), (s.getMaxValue() - s.getMinValue()) / (large ? 5f : 20f));
                    s.setValue(s.getValue() + sign * step);
                }
            }
        };
        return value;
    }

    private static Supplier<String> slider(NodeVtable vt, final ExactSlider s) {
        Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                return number(s.getValue(), 0f, 1f);
            }
        };
        vt.controlType = ControlTypes.SLIDER;
        vt.onActivate = null;
        vt.stateText = value;
        vt.onAdjust = new NodeVtable.Adjust() {
            @Override
            public void adjust(int sign, boolean large) {
                s.setValue(MathUtils.clamp(s.getValue() + sign * (large ? 0.2f : 0.05f), 0f, 1f));
                s.userChangedValue.dispatch(s.getValue());
            }
        };
        return value;
    }

    private static String number(float v, float min, float max) {
        if (min == 0f && max == 1f) {
            return Loc.get("ui", "value.percent", "value", Math.round(v * 100));
        }
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(Math.round(v * 100) / 100f);
    }

    // The list the game drops down is drawn over the page; the mod opens its
    // own (DropdownScreen) and chooses as a pick from the game's list does.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Supplier<String> dropdown(NodeVtable vt, final Actor a, final String name) {
        final Class<?> owner = a instanceof Dropdown ? Dropdown.class : FilteredDropdown.class;
        final Array items = Game.field(a, owner, "items");
        final Selection selection = Game.field(a, owner, "selection");
        final Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                Object chosen = selection.first();
                return chosen == null ? null : label(a, owner, chosen);
            }
        };
        vt.controlType = ControlTypes.DROPDOWN;
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                if (Actors.isDisabled(a)) {
                    return;
                }
                List<String> labels = new ArrayList<String>();
                for (int i = 0; i < items.size; i++) {
                    labels.add(label(a, owner, items.get(i)));
                }
                DropdownScreen.open(name, labels, items.indexOf(selection.first(), false), new IntConsumer() {
                    @Override
                    public void accept(int index) {
                        selection.choose(items.get(index));
                    }
                }, value);
            }
        };
        return value;
    }

    // The game names no head, face or hair: they are described from its pictures. One it did not ship is a number.
    private static String look(Object item, int at) {
        String id = item instanceof HumanSkin.Part ? ((HumanSkin.Part) item).id : null;
        String said = id == null ? null : Loc.getOrDefault("ui", "part." + id, null);
        if (said == null && UNNAMED.add("part." + id)) {
            WmLog.info("appearance without a description: " + id);
        }
        return said != null ? said : String.valueOf(at + 1);
    }

    // A grid of pictures, in the grid's own order.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Supplier<String> swatches(NodeVtable vt, final SwatchGridDropdown a, final String name) {
        final Array items = Game.field(a, SwatchGridDropdown.class, "items");
        final Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                int at = items.indexOf(a.getSelectedItem(), true);
                return at < 0 ? null : look(items.get(at), at);
            }
        };
        List<String> labels = new ArrayList<String>();
        for (int i = 0; i < items.size; i++) {
            labels.add(look(items.get(i), i));
        }
        return pick(vt, a, name, labels, value, new IntConsumer() {
            @Override
            public void accept(int index) {
                a.setSelectedItem(items.get(index));
                a.userSelectionChanged.dispatch(items.get(index));
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Supplier<String> colours(NodeVtable vt, final ColorPickerDropdown a, final String name) {
        final Array<com.worldwalkergames.render.FColor> swatches = Game.field(a,
                ColorPickerDropdown.class, "swatches");
        final Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                return Colours.name(a.getSelectedColor());
            }
        };
        List<String> labels = new ArrayList<String>();
        final List<com.worldwalkergames.render.FColor> offered = new ArrayList<com.worldwalkergames.render.FColor>();
        for (int i = 0; i < swatches.size; i++) {
            offered.add(swatches.get(i));
        }
        if (swatches.size < 2) {
            // Any colour can be pointed at in the game's picker: here, those of a palette, the one it has first.
            com.worldwalkergames.render.FColor now = a.getSelectedColor();
            offered.addAll(Colours.palette(now.a));
            boolean listed = false;
            for (com.worldwalkergames.render.FColor c : offered) {
                listed |= Colours.same(c, now);
            }
            if (!listed) {
                offered.add(0, new com.worldwalkergames.render.FColor(now));
            }
        }
        for (com.worldwalkergames.render.FColor c : offered) {
            labels.add(Colours.name(c));
        }
        return pick(vt, a, name, labels, value, new IntConsumer() {
            @Override
            public void accept(int index) {
                a.setSelectedColor(offered.get(index));
                a.userSelectionChanged.dispatch(offered.get(index));
            }
        });
    }

    private static Supplier<String> pick(NodeVtable vt, final Actor a, final String name, final List<String> labels,
            final Supplier<String> value, final IntConsumer choose) {
        vt.controlType = ControlTypes.DROPDOWN;
        vt.onActivate = labels.isEmpty() ? null : new Runnable() {
            @Override
            public void run() {
                if (!Actors.isDisabled(a)) {
                    DropdownScreen.open(name, labels, labels.indexOf(value.get()), choose, value);
                }
            }
        };
        return value;
    }

    // The widget's own toString(item), which its users override; the searchable kind calls it getItemName.
    private static String label(Actor a, Class<?> owner, Object item) {
        String method = owner == FilteredDropdown.class ? "getItemName" : "toString";
        for (Class<?> c = a.getClass(); c != null && owner.isAssignableFrom(c); c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(method) && m.getParameterTypes().length == 1 && !m.isBridge()) {
                    return Actors.clean(Game.<String>call(a, c, method, item));
                }
            }
        }
        return Actors.clean(String.valueOf(item));
    }

    // ---- text fields ----

    // A hidden password is as hidden from the ear: as many stars as the field draws.
    private static String drawn(TextField f) {
        return f.isPasswordMode() ? f.getText().replaceAll("(?s).", "*") : f.getText();
    }

    private static Supplier<String> field(NodeVtable vt, final TextField f) {
        vt.controlType = ControlTypes.TEXT_FIELD;
        vt.textField = new wm.core.text.TextField() {
            @Override
            public String text() {
                return drawn(f);
            }

            @Override
            public int caret() {
                return f.getCursorPosition();
            }

            @Override
            public int anchor() {
                return f.getSelection().isEmpty() ? -1 : f.getSelectionStart();
            }
        };
        // A field is edited as long as focus is on it; Up, Down and Tab leave it.
        vt.onFocus = new Runnable() {
            @Override
            public void run() {
                if (!f.isDisabled() && f.getStage() != null) {
                    f.getStage().setKeyboardFocus(f);
                    f.setCursorPosition(f.getText().length());
                }
            }
        };
        vt.onBlur = new Runnable() {
            @Override
            public void run() {
                f.clearSelection();
                if (f.getStage() != null && f.getStage().getKeyboardFocus() == f) {
                    f.getStage().setKeyboardFocus(null);
                }
            }
        };
        vt.onActivate = vt.onFocus;
        return new Supplier<String>() {
            @Override
            public String get() {
                String text = drawn(f);
                return text.isEmpty() ? Loc.get("ui", "text.blank")
                        : f.isPasswordMode() ? wm.core.text.TextEcho.echo(text) : text;
            }
        };
    }
}
