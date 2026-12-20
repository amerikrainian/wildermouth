package wm.module.screens;

import java.util.List;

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
        // A message box is its text, which focus lands on.
        if (p instanceof MessageBoxDialog) {
            return null;
        }
        List<String> texts = Actors.texts(p.getDisplay());
        return texts.isEmpty() ? null : texts.get(0);
    }

    @Override
    public void build(GraphBuilder b) {
        IPopUp p = popup();
        if (p instanceof NewGameDialog && NewGameNodes.emit(b, (NewGameDialog) p)) {
            return;
        }
        List<List<Blocks.Item>> rows = Blocks.of(p.getDisplay());
        // The title is the screen's name, said as it opens.
        if (rows.size() > 1 && rows.get(0).size() == 1 && !rows.get(0).get(0).control
                && rows.get(0).get(0).text.equals(screenName())) {
            rows.remove(0);
        }
        new ActorNodes(b, p.getClass().getSimpleName()).emit(rows);
    }
}
