package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.ui.Screen;
import com.worldwalkergames.legacy.ui.comics.ComicClickthrough;
import com.worldwalkergames.legacy.ui.interval.IntervalChoicesPanel;
import com.worldwalkergames.legacy.ui.interval.IntervalLaborsPanel;
import com.worldwalkergames.legacy.ui.interval.IntervalScreen;
import com.worldwalkergames.legacy.ui.interval.IntervalTidingsPanel;

import wm.core.buffers.EventLog;
import wm.core.graph.GraphBuilder;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.Game;

/**
 * Between two chapters: the years' tidings as comics, a hero's change to
 * accept or refuse, the workshop, and the pages of figures, read as laid out.
 */
public final class IntervalNodes extends AccessScreen {
    private final Comics.Reader reader;
    private final WorkshopNodes workshop;

    public IntervalNodes(GraphNavigator nav, EventLog events) {
        this.reader = new Comics.Reader(nav, events);
        this.workshop = new WorkshopNodes(nav);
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

    /** The dependencies of the workshop up now, at a chapter's end or over the map; or null. */
    public static LegacyViewDependencies workshop() {
        if (Game.content() instanceof IntervalScreen) {
            return Game.field(Game.content(), Screen.class, "dependencies");
        }
        for (com.worldwalkergames.ui.popup.IPopUp p : Game.popups()) {
            if (p instanceof com.worldwalkergames.legacy.game.campaign.ui.LaborsScreenPopup) {
                return Game.field(p, com.worldwalkergames.legacy.ui.PopUp.class, "dependencies");
            }
        }
        return null;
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

    /** On a page that tells a story the game's own keys work, as in any story: F skips, Z goes back. */
    @Override
    public boolean allowsTypeahead() {
        Actor display = display();
        return display == null || find(display, IntervalTidingsPanel.class) == null;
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

    static <T extends Actor> T find(Actor in, Class<T> kind) {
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
        // The bar is drawn as one row, title and buttons; here a line each.
        List<List<Blocks.Item>> rows = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rest(display)) {
            for (Blocks.Item item : row) {
                rows.add(new ArrayList<Blocks.Item>(java.util.Collections.singletonList(item)));
            }
        }
        String title = screenName();
        while (rows.size() > 1 && !rows.get(0).get(0).control && title != null
                && title.contains(rows.get(0).get(0).text)) {
            rows.remove(0);
        }
        // Next and Menu are drawn in the bar above the page; they read after it.
        int bar = 0;
        while (bar < rows.size() && rows.get(bar).get(0).control) {
            bar++;
        }
        java.util.Collections.rotate(rows, -bar);
        for (Actor panel : panels(display)) {
            if (panel instanceof IntervalLaborsPanel) {
                workshop.emit(b, d, (IntervalLaborsPanel) panel);
            } else if (panel instanceof IntervalChoicesPanel) {
                choice(b, d, panel, rows);
                return;
            } else {
                comic(b, d, panel);
            }
        }
        b.beginStop("page");
        new ActorNodes(b, "page").emit(rows);
    }

    // A change to accept or refuse: the question, what it would give, the answers and the bar, all one list.
    private void choice(GraphBuilder b, LegacyViewDependencies d, Actor panel, List<List<Blocks.Item>> bar) {
        ComicClickthrough comic = find(panel, ComicClickthrough.class);
        List<List<Blocks.Item>> rows = comic == null ? Blocks.of(panel)
                : Blocks.of(panel, Arrays.<Actor>asList(comic));
        b.beginStop("choice");
        ActorNodes nodes = new ActorNodes(b, "controls");
        if (comic != null) {
            // The heading stays above the question, which takes the focus as it appears.
            if (!rows.isEmpty() && !rows.get(0).get(0).control) {
                nodes.emit(java.util.Collections.singletonList(rows.remove(0)));
            }
            read(b, d, comic);
        }
        nodes.emit(rows);
        new ActorNodes(b, "page").emit(bar);
    }

    private void comic(GraphBuilder b, LegacyViewDependencies d, Actor panel) {
        ComicClickthrough comic = find(panel, ComicClickthrough.class);
        if (comic != null) {
            b.beginStop("comic");
            read(b, d, comic);
        }
        b.beginStop("controls");
        new ActorNodes(b, "controls").emit(comic == null ? Blocks.of(panel)
                : Blocks.of(panel, Arrays.<Actor>asList(comic)));
    }

    private void read(GraphBuilder b, LegacyViewDependencies d, ComicClickthrough comic) {
        reader.emit(b, comic, d, new Runnable() {
            @Override
            public void run() {
                com.worldwalkergames.legacy.game.mission.InputActionBus bus = Game.field(Game.content(),
                        IntervalScreen.class, "actionBus");
                bus.dispatch(com.worldwalkergames.legacy.options.Keymap.Actions.comics_nextPanel);
            }
        });
    }
}
