package wm.module.screens;

import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.worldwalkergames.legacy.ui.menu.RootMenuScreen;

import wm.core.graph.GraphBuilder;
import wm.core.nav.AccessScreen;
import wm.module.Game;

/**
 * The title screen. RootMenu keeps every panel it can show on its stage, the
 * hidden ones faded out, and says which is up in currentContent. One stop
 * holds that panel; the second the rest of the page: who is playing, the
 * version and the link icons.
 */
public final class RootMenuNodes extends AccessScreen {
    private static Object menu() {
        Object content = Game.content();
        return content instanceof RootMenuScreen ? Game.field(content, RootMenuScreen.class, "content") : null;
    }

    private static Actor part(Object menu, String name) {
        return Game.field(menu, menu.getClass(), name);
    }

    @Override
    public String key() {
        return "title";
    }

    @Override
    public boolean isActive() {
        return menu() != null;
    }

    @Override
    public int layer() {
        return 1;
    }

    /** The panel up: a move from one to another is a new page. */
    @Override
    public Object occasion() {
        return part(menu(), "currentContent");
    }

    // The host's button beside each player says only what it does.
    private static void kick(List<Blocks.Item> row) {
        Blocks.Item last = row.get(row.size() - 1);
        String kick = Actors.clean(Game.ui("multi.quickKick"));
        if (row.size() == 2 && !row.get(0).control && last.control && kick != null
                && kick.equals(Actors.joined(last.actor))) {
            last.text = kick + " " + row.get(0).text;
        }
    }

    @Override
    public void build(GraphBuilder b) {
        Object menu = menu();
        Actor panel = menu == null ? null : part(menu, "currentContent");
        if (panel == null) {
            return;
        }
        List<List<Blocks.Item>> rows = Blocks.of(panel);
        if (rows.isEmpty()) {
            return; // fading in: nothing to land on yet, and the page must not take the landing
        }
        b.beginStop("panel");
        new ActorNodes(b, "panel").emit(rows);
        b.beginStop("page");
        ActorNodes page = new ActorNodes(b, "page");
        for (String name : new String[] {"playingAsBar", "version", "links", "promo", "multiplayerStatusBar",
                "crossplayBar"}) {
            Actor a = part(menu, name);
            if (a != null && a.getStage() != null) {
                List<List<Blocks.Item>> bar = Blocks.of(a);
                for (List<Blocks.Item> row : bar) {
                    kick(row);
                }
                page.emit(bar);
            }
        }
    }
}
