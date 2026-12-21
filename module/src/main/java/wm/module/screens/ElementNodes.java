package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.menu.AchievementsDialog;
import com.worldwalkergames.ui.AutoSwapDrawable;
import com.worldwalkergames.ui.NiceButtonBase;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;

/**
 * The elemental weapons unlocked, among the achievements: drawn as a grid of
 * pictures, a weapon a row and an element a column, each plain until it is
 * unlocked. A line per weapon says those it has; review says what each does.
 */
final class ElementNodes {
    private ElementNodes() {
    }

    /** The grid, while its tab is the open one; else null. */
    static Actor grid(AchievementsDialog p) {
        NiceButtonBase tab = Game.field(p, AchievementsDialog.class, "elementalWeaponsBtn");
        Table interior = Game.field(p, AchievementsDialog.class, "interior");
        ScrollPane scroll = tab == null || !tab.isChecked() || interior == null ? null
                : IntervalNodes.find(interior, ScrollPane.class);
        return scroll == null ? null : scroll.getActor();
    }

    // The picture's name in the game's skin, "icon_weaponBowFire": the game settles there what is unlocked,
    // from the player's legacy, this company's and its options together.
    private static String picture(Actor a) {
        if (!(a instanceof Image) || !(((Image) a).getDrawable() instanceof AutoSwapDrawable)) {
            return null;
        }
        String name = ((AutoSwapDrawable) ((Image) a).getDrawable()).bestName();
        return name == null ? null : name.endsWith("2x") ? name.substring(0, name.length() - 2) : name;
    }

    static void emit(GraphBuilder b, AchievementsDialog p, Actor grid) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        List<String> elements = new ArrayList<String>();
        String weapon = null;
        List<Boolean> unlocked = new ArrayList<Boolean>();
        for (Actor a : ((Group) grid).getChildren().toArray()) {
            String text = Actors.ownText(a);
            String picture = picture(a);
            if (text != null) {
                weapon = text;
                unlocked.clear();
            } else if (picture != null && picture.startsWith("icon_element")) {
                elements.add(picture.substring("icon_element".length()));
            } else if (picture != null && weapon != null && unlocked.size() < elements.size()) {
                unlocked.add(picture.endsWith(elements.get(unlocked.size())));
                if (unlocked.size() == elements.size()) {
                    b.addItem(ControlId.structural(CompositeKey.of("elemental", weapon)),
                            line(d, weapon, elements, new ArrayList<Boolean>(unlocked)));
                }
            }
        }
    }

    private static NodeVtable line(final LegacyViewDependencies d, String weapon, final List<String> elements,
            final List<Boolean> unlocked) {
        List<String> has = new ArrayList<String>();
        for (int i = 0; i < elements.size(); i++) {
            if (unlocked.get(i)) {
                has.add(name(d, elements.get(i)));
            }
        }
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.announcements = Arrays.asList(ActorNodes.part(weapon, AnnouncementKinds.LABEL),
                ActorNodes.part(has.isEmpty() ? Loc.get("ui", "elements.none") : Actors.join(has),
                        AnnouncementKinds.VALUE));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                List<String> out = new ArrayList<String>();
                for (int i = 0; i < elements.size(); i++) {
                    String who = Loc.get("ui", unlocked.get(i) ? "elements.unlocked" : "elements.locked", "element",
                            name(d, elements.get(i)));
                    String does = Actors.clean(d.gameStrings.ui(key(elements.get(i)) + ".description"));
                    out.add(does == null ? who : Loc.get("ui", "comic.says", "who", who, "text", does));
                }
                return out;
            }
        };
        return vt;
    }

    private static String key(String element) {
        return "element." + element.toLowerCase(java.util.Locale.ROOT);
    }

    private static String name(LegacyViewDependencies d, String element) {
        return Actors.clean(d.gameStrings.ui(key(element)));
    }
}
