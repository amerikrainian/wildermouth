package wm.module.screens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.EntitiesCollection;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.ui.EntityCoin;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.mission.model.StaticScenery;
import com.worldwalkergames.legacy.game.model.Attachments;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.SkinBuilder;
import com.worldwalkergames.legacy.game.model.SkinLayer;
import com.worldwalkergames.legacy.game.model.item.Item;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.server.context.ServerDataContext.ItemDTO;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl;
import com.worldwalkergames.legacy.ui.component.PuppetWidget;
import com.worldwalkergames.render.FColor;
import com.worldwalkergames.ui.FancyButton;
import com.worldwalkergames.ui.NiceButton;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.contracts.WmLog;
import wm.core.graph.GraphNode;
import wm.core.loc.Loc;
import wm.core.looks.Look;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.Game;

/**
 * What the thing under the cursor looks like. Items, creatures and what can
 * become of a body are told in locale/en/looks.json, which tools/looks writes;
 * a hero is put together from those and from the parts the player chose.
 */
public final class Looks {
    private Looks() {
    }

    private static final String TABLE = "looks";
    private static final Set<String> UNTOLD = new HashSet<String>();

    /** The subject of an empty slot: not whatever else the screen is about. */
    static final Object NOTHING = new Object();

    /** An item by its kind, on whoever would have it: one not made yet. */
    static final class Kind {
        final String id;
        final Entity hero;

        Kind(String id, Entity hero) {
            this.id = id;
            this.hero = hero;
        }
    }

    /** What to say of the focused control: how the thing it is about looks, or that there is no telling. */
    public static String say(GraphNavigator nav) {
        Object subject = subject(nav);
        String said = subject == null ? null : tell(subject);
        return said != null ? said : Loc.get("ui", "state.unavailable");
    }

    // ---- what the control is about ----

    private static Object subject(GraphNavigator nav) {
        GraphNode node = nav.focusedNode();
        if (node == null) {
            return null;
        }
        Object told = node.vtable.subject;
        if (told instanceof Supplier) {
            told = ((Supplier<?>) told).get();
        }
        if (told != null) {
            return told;
        }
        Object at = node.id.reference;
        Object found = at instanceof Actor ? within((Actor) at) : at instanceof ComicPanel ? at : null;
        // An empty slot has nothing in it to look at.
        return found != null || at instanceof Actor && Actors.isDisabled((Actor) at) ? found : alone(nav.screen());
    }

    // A popup that draws one figure is about it, whichever of its lines is read.
    private static Object alone(AccessScreen screen) {
        IPopUp p = screen instanceof PopupScreen ? ((PopupScreen) screen).popup() : null;
        if (p == null) {
            return null;
        }
        Map<Object, Object> figures = new LinkedHashMap<Object, Object>();
        figures(p.getDisplay(), figures);
        return figures.size() == 1 ? figures.values().iterator().next() : null;
    }

    private static void figures(Actor a, Map<Object, Object> out) {
        if (a == null || !Actors.shown(a)) {
            return;
        }
        Object own = figure(a);
        if (own instanceof Entity) {
            out.put(((Entity) own).id, own);
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                figures(child, out);
            }
        }
    }

    private static Object figure(Actor a) {
        return a instanceof PuppetWidget ? ((PuppetWidget) a).getEntity()
                : a instanceof EntityCoin ? Game.<Object>field(a, EntityCoin.class, "entity") : null;
    }

    /** What the widget draws or stands for: an item, a figure, a comic's cast. */
    static Object within(Actor a) {
        Object data = a instanceof OptionButton ? ((OptionButton<?>) a).getUserData()
                : a instanceof NiceButton ? ((NiceButton<?>) a).getUserData()
                : a instanceof FancyButton ? ((FancyButton<?>) a).getUserData() : null;
        if (data instanceof Item || data instanceof Entity) {
            return data;
        }
        Object own = figure(a);
        if (own != null) {
            return own;
        }
        if (a instanceof PanelDisplayImpl) {
            return ((PanelDisplayImpl) a).getPanel();
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                Object found = Actors.shown(child) ? within(child) : null;
                if (found != null) {
                    return found;
                }
            }
        }
        if (data instanceof EID) {
            LegacyViewDependencies d = Game.dependencies();
            return d == null || d.entities == null ? null : d.entities.entity((EID) data);
        }
        return data instanceof String && kind((String) data) != null ? new Kind((String) data, null) : null;
    }

    private static ItemDTO kind(String id) {
        LegacyViewDependencies d = Game.dependencies();
        return d == null || d.dataContext == null ? null : d.dataContext.getItemData(d.entities).itemsById.get(id);
    }

    // ---- telling it ----

    private static String tell(Object subject) {
        if (subject instanceof Iterable) { // several, each by name
            List<String> said = new ArrayList<String>();
            for (Object one : (Iterable<?>) subject) {
                String look = tell(one);
                if (look != null) {
                    String name = one instanceof Entity ? name((Entity) one) : one instanceof Item ? name((Item) one) : null;
                    said.add(name == null ? look : Loc.get("ui", "comic.says", "who", name, "text", look));
                }
            }
            return said.isEmpty() ? null : join(said);
        }
        if (subject instanceof Kind) {
            Kind kind = (Kind) subject;
            Own worn = new Own(kind.hero == null ? null : Status.any(kind.hero));
            return sentence(item(kind.id, worn, null));
        }
        if (subject instanceof Item) {
            Item item = (Item) subject;
            EntitiesCollection all = item.getParentEntity() == null ? null : item.getParentEntity().parentCollection;
            Entity owner = all == null || item.owner == null ? null : all.entity(item.owner);
            return sentence(item(item.itemId, new Own(owner == null ? null : Status.any(owner)), item));
        }
        if (subject instanceof ComicPanel) {
            return tell(cast((ComicPanel) subject));
        }
        if (!(subject instanceof Entity)) {
            return null;
        }
        Entity e = (Entity) subject;
        Individual body = Individual.any(e);
        Status status = Status.any(e);
        StaticScenery prop = (StaticScenery) e.anyComponent(StaticScenery.class);
        if (body == null && prop != null && prop.image != null) {
            // By the picture it has now: a lamp put out has another. Plain ones have no telling, and no complaint.
            String look = Loc.getOrDefault(TABLE, "prop." + Look.file(prop.image).replaceFirst("\\.\\w+$", ""), null);
            return look == null || look.isEmpty() ? null : sentence(look);
        }
        if (body == null || status == null) {
            return Item.any(e) != null ? tell(Item.any(e)) : null;
        }
        return status.hasAspect("humanRig") ? person(e, body, status) : creature(body, status);
    }

    private static String name(Entity e) {
        LegacyViewDependencies d = Game.dependencies();
        return d == null ? null : Actors.clean(d.gameStrings.shortName(d.entities != null ? d.entities : e.parentCollection, e));
    }

    private static String name(Item item) {
        LegacyViewDependencies d = Game.dependencies();
        return d == null || d.entities == null ? null : Actors.clean(d.gameStrings.bestName(d.entities, item));
    }

    private static List<Entity> cast(ComicPanel panel) {
        LegacyViewDependencies d = Game.dependencies();
        List<Entity> out = new ArrayList<Entity>();
        for (int i = 0; d != null && d.entities != null && i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            Entity who = slot == null || slot.entityId == null || slot.assetSpec != null ? null : d.entities.entity(slot.entityId);
            if (who != null && !out.contains(who)) {
                out.add(who);
            }
        }
        return out;
    }

    private static String told(String key) {
        String said = Loc.getOrDefault(TABLE, key, null);
        if (said == null && UNTOLD.add(key)) {
            WmLog.info("a look without a description: " + key);
        }
        return said == null || said.isEmpty() ? null : said; // empty: there is nothing to see of it
    }

    private static String item(String id, Function<String, String> colours, final Item item) {
        final Function<String, String> own = colours;
        return Look.fill(told("item." + id), new Function<String, String>() {
            @Override
            public String apply(String marker) {
                return marker.equals("trim") ? trim(item) : own.apply(marker);
            }
        });
    }

    // The metal the player chose for an armor; silver until they do.
    private static String trim(Item item) {
        int at = item == null || item.customizationAspects == null ? -1 : item.selectedCustomizationAspectIndex;
        String id = at < 0 || at >= item.customizationAspects.size ? "" : item.customizationAspects.get(at).id;
        return Loc.get("ui", id.endsWith("gold") ? "look.gold" : "look.silver");
    }

    /** A person's own colours, as the game draws them now: age, magic and all. */
    private static final class Own implements Function<String, String> {
        private final Object colours;

        Own(Status status) {
            colours = status == null || status.getAnyAspect("humanSkin_colorSelections") == null ? null
                    : Game.call(null, SkinBuilder.class, "getRigColors", status);
        }

        @SuppressWarnings("unchecked")
        <T> T of(String field) {
            return colours == null ? null : (T) Game.field(colours, colours.getClass(), field);
        }

        @Override
        public String apply(String marker) {
            FColor c = of(marker.equals("primary") ? "tint1" : marker.equals("secondary") ? "tint2" : marker);
            return c == null ? Loc.get("ui", "look.dyed") : Colours.plain(c).toLowerCase(Locale.ROOT);
        }
    }

    private static String creature(Individual body, Status status) {
        List<String> said = new ArrayList<String>();
        Array<Individual.Layer> layers = body.monsterLayers != null && body.monsterLayers.notEmpty() ? body.monsterLayers : body.layers;
        if (layers.size > 1) {
            // Put together at random: the body, then what this one has.
            List<String> has = new ArrayList<String>();
            for (Individual.Layer l : layers) {
                String name = Look.file(l.name);
                if (name.endsWith("_body")) {
                    add(said, told("creature." + name));
                } else {
                    String part = Loc.getOrDefault(TABLE, "part." + name, null);
                    if (part != null) { // what they all have is told of with the body
                        has.add(part);
                    }
                }
            }
            if (!has.isEmpty()) {
                said.add(Loc.get("ui", "look.with", "what", list(has)));
            }
        } else {
            for (Individual.Layer l : layers) {
                add(said, told("creature." + Look.file(l.name)));
            }
        }
        changes(status, new Own(status), said);
        return said.isEmpty() ? null : join(said);
    }

    private static String person(Entity e, Individual body, Status status) {
        Own colours = new Own(status);
        List<String> said = new ArrayList<String>();
        Attachments gear = Attachments.any(e);
        if (!body.showBody) { // a dummy the game shows an item on
            List<String> held = new ArrayList<String>();
            for (Item item : gear == null ? Collections.<Item>emptyList() : items(e, gear.carried)) {
                add(held, item(item.itemId, colours, item));
            }
            return held.isEmpty() ? null : sentence(list(held));
        }
        changes(status, colours, said);
        List<String> wears = new ArrayList<String>();
        List<String> trinkets = new ArrayList<String>();
        List<String> carries = new ArrayList<String>();
        List<String> back = new ArrayList<String>();
        boolean bare = status.hasAspect("humanSkin_suppressClothes");
        boolean unarmed = status.hasAspect("doNotShowWeapons");
        if (gear != null) {
            for (Item item : items(e, gear.equipped)) {
                boolean held = item.category.isWeapon || item.category.isOffhand;
                if (held ? !unarmed : !bare) {
                    add(held ? carries : item.category.isArmor ? wears : trinkets, item(item.itemId, colours, item));
                }
            }
            for (Item item : items(e, gear.inactive)) {
                if (!bare && !unarmed && item.category.isWeapon && onBack(item)) {
                    add(back, item(item.itemId, colours, item));
                }
            }
        }
        if (status.hasAspect("humanSkin_naturalHead")) {
            head(status, colours, said);
        }
        if (colours.colours != null) {
            said.add(Loc.get("ui", "look.skin", "colour", colours.apply("skin")));
        }
        phrase(said, "look.wears", wears);
        phrase(said, "look.carries", carries);
        phrase(said, "look.back", back);
        phrase(said, "look.trinkets", trinkets);
        return said.isEmpty() ? null : join(said);
    }

    private static boolean onBack(Item item) {
        for (SkinLayer l : item.layers) {
            if (l.inactiveGrip != null && l.inactiveGrip != SkinLayer.Grip.none && !"hide".equals(l.inactiveGrip.name())) {
                return true;
            }
        }
        return false;
    }

    private static List<Item> items(Entity e, Array<EID> ids) {
        List<Item> out = new ArrayList<Item>();
        for (int i = 0; i < ids.size; i++) {
            Item item = Item.byId(e.parentCollection, ids.get(i));
            if (item != null) {
                out.add(item);
            }
        }
        return out;
    }

    // Head, face and hair, then what is added to them: a beard.
    private static void head(Status status, Own colours, List<String> said) {
        AspectInstance chosen = status.getAnyAspect("humanSkin_headFaceHair");
        if (chosen == null) {
            return;
        }
        if (!status.hasAspect("humanSkin_suppressHair")) {
            String hair = part(chosen.aspect, 2);
            Float streaks = colours.of("streakValue");
            if (hair != null) {
                said.add(Loc.get("ui", streaks != null && streaks > 0.3f ? "look.hair_streaked" : "look.hair", "what", hair,
                        "colour", colours.apply("hair"), "streaks", colours.apply("streakColor")));
            }
        }
        List<String> face = new ArrayList<String>();
        add(face, part(chosen.aspect, 1));
        add(face, part(chosen.aspect, 0));
        for (AspectInstance extra : status.aspects.values()) {
            if (extra.aspect.id.startsWith("humanSkin_extra")) {
                add(face, part(extra.aspect, 1));
            }
        }
        Float wrinkles = colours.of("wrinkleValue");
        if (wrinkles != null && wrinkles > 0.3f) {
            face.add(Loc.get("ui", "look.wrinkled"));
        }
        if (!face.isEmpty()) {
            said.add(Loc.get("ui", "look.face", "what", Actors.join(face)));
        }
    }

    private static String part(Aspect chosen, int at) {
        String id = chosen.getParameterString(at);
        if (id == null || id.isEmpty() || id.equals("beard_none")) {
            return null;
        }
        String said = Loc.getOrDefault("ui", "part." + id, null);
        if (said == null && UNTOLD.add(id)) {
            WmLog.info("a part of a hero without a description: " + id);
        }
        return said == null ? null : said.substring(0, 1).toLowerCase(Locale.ROOT) + said.substring(1);
    }

    private static final String[] SIDES = {"Left", "Right", "left", "right"};

    /** What has become of the body: transformations in the look chosen for them, prosthetics, scars, pets. */
    private static void changes(Status status, final Own colours, List<String> said) {
        List<String> ids = new ArrayList<String>(status.aspects.keySet());
        Collections.sort(ids, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) { // the greatest change first; left before right
                return rank(a) != rank(b) ? rank(a) - rank(b) : a.compareTo(b);
            }
        });
        Set<String> before = new HashSet<String>();
        for (String id : ids) {
            Aspect aspect = status.aspects.get(id).aspect;
            String key = null;
            if (id.startsWith("themePiece_")) {
                String rest = id.substring("themePiece_".length());
                int at = rest.lastIndexOf('_');
                key = at < 0 ? null : "theme." + rest.substring(0, at) + "." + rest.substring(at + 1);
                String skin = at < 0 ? null : skin(status, rest.substring(0, at));
                if (skin != null && Loc.getOrDefault(TABLE, leftOf(key) + "." + skin, null) != null) {
                    key += "." + skin;
                }
            } else if (!id.startsWith("themeSkin_") && aspect.skinLayers != null && aspect.skinLayers.notEmpty()) {
                key = "body." + id.replaceAll("[^\\w.-]", "_");
            }
            if (key == null) {
                continue;
            }
            String left = leftOf(key);
            final boolean right = !left.equals(key);
            String limb = right ? limb(key) : null;
            if (limb != null && before.contains(left)) {
                said.add(Loc.get("ui", "look.same", "limb", limb));
                continue;
            }
            before.add(key);
            add(said, Look.fill(told(Loc.getOrDefault(TABLE, key, null) != null ? key : left), new Function<String, String>() {
                @Override
                public String apply(String marker) {
                    return marker.equals("side") ? Loc.get("ui", right ? "look.right" : "look.left") : colours.apply(marker);
                }
            }));
        }
    }

    private static int rank(String id) {
        return id.toLowerCase(Locale.ROOT).contains("pet") ? 3 : id.toLowerCase(Locale.ROOT).endsWith("head") ? 0
                : id.startsWith("theme") ? 1 : 2;
    }

    private static String leftOf(String key) {
        return key.replace("Right", "Left").replace(".right", ".left");
    }

    private static String limb(String key) {
        String low = key.toLowerCase(Locale.ROOT);
        return low.contains("arm") ? Loc.get("ui", "look.arm") : low.contains("leg") ? Loc.get("ui", "look.leg") : null;
    }

    private static String skin(Status status, String theme) {
        for (AspectInstance a : status.aspects.values()) {
            if (theme.equals(a.aspect.themeSkin) && a.aspect.id.startsWith("themeSkin_")) {
                return a.aspect.id.substring("themeSkin_".length());
            }
        }
        return null;
    }

    // ---- words ----

    private static void add(List<String> to, String said) {
        if (said != null) {
            to.add(said);
        }
    }

    private static void phrase(List<String> said, String key, List<String> what) {
        if (!what.isEmpty()) {
            said.add(Loc.get("ui", key, "what", list(what)));
        }
    }

    private static String list(List<String> what) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < what.size(); i++) {
            out.append(i == 0 ? "" : i < what.size() - 1 ? "; " : "; " + Loc.get("ui", "look.and") + " ").append(what.get(i));
        }
        return out.toString();
    }

    private static String sentence(String phrase) {
        return phrase == null ? null : Look.capital(phrase) + ".";
    }

    private static String join(List<String> sentences) {
        StringBuilder out = new StringBuilder();
        for (String s : sentences) {
            out.append(out.length() == 0 ? "" : " ").append(s);
        }
        return out.toString();
    }
}
