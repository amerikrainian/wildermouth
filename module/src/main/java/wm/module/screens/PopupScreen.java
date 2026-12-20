package wm.module.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.worldwalkergames.legacy.ui.MessageBoxDialog;
import com.worldwalkergames.legacy.ui.menu.NewGameDialog;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.core.graph.GraphBuilder;
import wm.core.nav.AccessScreen;
import wm.module.Game;

/**
 * One level of the game's popup stack. Each level is a screen of its own, so
 * closing a popup returns to the place left in the one beneath.
 */
public final class PopupScreen extends AccessScreen {
    public static final int LEVELS = 8;

    private final int level;

    public PopupScreen(int level) {
        this.level = level;
    }

    private IPopUp popup() {
        List<IPopUp> all = Game.popups();
        return level < all.size() ? all.get(level) : null;
    }

    @Override
    public String key() {
        return "popup" + level;
    }

    @Override
    public boolean isActive() {
        IPopUp p = popup();
        return p != null && p.getDisplay() != null;
    }

    @Override
    public Object occasion() {
        return popup();
    }

    @Override
    public int layer() {
        return 10 + level;
    }

    @Override
    public String screenName() {
        IPopUp p = popup();
        // A message box is its question, said whole; focus lands on the answers.
        if (p instanceof MessageBoxDialog) {
            List<String> said = new ArrayList<String>();
            for (List<Blocks.Item> row : Blocks.of(p.getDisplay())) {
                if (!holdsControl(row)) {
                    said.add(row.get(0).text);
                }
            }
            return said.isEmpty() ? null : Actors.join(said);
        }
        List<String> texts = Actors.texts(p.getDisplay());
        return texts.isEmpty() ? null : texts.get(0);
    }

    private static boolean holdsControl(List<Blocks.Item> row) {
        for (Blocks.Item item : row) {
            if (item.control) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void build(GraphBuilder b) {
        IPopUp p = popup();
        if (p instanceof NewGameDialog && NewGameNodes.emit(b, (NewGameDialog) p)) {
            return;
        }
        List<List<Blocks.Item>> rows = Blocks.of(p.getDisplay());
        if (p instanceof MessageBoxDialog) {
            List<List<Blocks.Item>> answers = new ArrayList<List<Blocks.Item>>();
            for (List<Blocks.Item> row : rows) {
                if (holdsControl(row)) {
                    answers.add(row);
                }
            }
            if (!answers.isEmpty()) {
                b.pushContext("box", new Supplier<String>() {
                    @Override
                    public String get() {
                        return null; // the question was the screen's name; it stays there to review
                    }
                });
                new ActorNodes(b, "box").emit(answers);
                b.popContext();
                for (List<Blocks.Item> row : rows) {
                    if (!holdsControl(row)) {
                        new ActorNodes(b, "text").emit(java.util.Collections.singletonList(row));
                    }
                }
                return;
            }
        }
        // The title is the screen's name, said as it opens.
        if (rows.size() > 1 && rows.get(0).size() == 1 && !rows.get(0).get(0).control
                && rows.get(0).get(0).text.equals(screenName())) {
            rows.remove(0);
        }
        // Tabs are a stop of their own, so the page's arrows stay on the page.
        List<List<Blocks.Item>> tabs = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rows) {
            boolean all = true;
            for (Blocks.Item item : row) {
                all &= item.control && ActorNodes.isPageTab(item.actor);
            }
            if (all) {
                tabs.add(row);
            }
        }
        if (tabs.size() + (tabs.isEmpty() ? 0 : tabs.get(0).size()) > 2 && tabs.size() < rows.size()) {
            rows.removeAll(tabs);
            b.beginStop("tabs");
            // However many stand side by side on the page, one after another here.
            ActorNodes nodes = new ActorNodes(b, "tabs");
            for (List<Blocks.Item> row : tabs) {
                for (Blocks.Item item : row) {
                    nodes.emit(item);
                }
            }
            b.beginStop("page");
        }
        new ActorNodes(b, p.getClass().getSimpleName()).emit(rows);
    }
}
