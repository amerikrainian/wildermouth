package wm.module.screens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.worldwalkergames.legacy.browse.LegacyBrowserScreen;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.Company;
import com.worldwalkergames.legacy.game.model.status.AspectInstance;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.mission.ui.MissionScreen;
import com.worldwalkergames.legacy.ui.CampaignScreen;
import com.worldwalkergames.legacy.ui.credits.GameResultsDisplay;
import com.worldwalkergames.legacy.ui.credits.GameResultsScreen;
import com.worldwalkergames.legacy.ui.menu.DungeonResultsDialog;

import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.nav.AccessScreen;
import wm.module.Game;

/** Whatever the game's current screen draws on its own stage, where no screen of ours reads it. */
public final class StageScreen extends AccessScreen {
    @Override
    public String key() {
        return "stage";
    }

    /** Which part of a story's ending is up, its summary, the credits, the heroes to keep: each is read from its top. */
    @Override
    public Object occasion() {
        Object content = Game.content();
        Object display = !(content instanceof GameResultsScreen) ? null
                : Game.field(content, GameResultsScreen.class, "creditsDisplay");
        return display == null ? content
                : java.util.Arrays.asList(content, Game.field(display, GameResultsDisplay.class, "displayState"));
    }

    @Override
    public boolean isActive() {
        // The map and a mission have screens of their own, which wait for them to be set up.
        Object content = Game.content();
        return content != null && !(content instanceof MissionScreen) && !(content instanceof CampaignScreen)
                && !(content instanceof com.worldwalkergames.legacy.game.dungeon.DungeonScreen)
                && !(content instanceof com.worldwalkergames.legacy.ui.interval.IntervalScreen)
                && !Game.stages().isEmpty();
    }

    @Override
    public String screenName() {
        Object content = Game.content();
        return !(content instanceof LegacyBrowserScreen) ? super.screenName() : LegacyNodes.title(
                Game.<LegacyViewDependencies>field(content, com.worldwalkergames.legacy.ui.Screen.class,
                        "dependencies"));
    }

    private static DungeonResultsDialog find(Actor in) {
        if (in instanceof DungeonResultsDialog) {
            return (DungeonResultsDialog) in;
        }
        if (in instanceof Group) {
            for (Actor child : ((Group) in).getChildren().toArray()) {
                DungeonResultsDialog found = find(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // The page draws every ode there is; the ones this run went with are on the company.
    private static void odes(GraphBuilder b, LegacyViewDependencies d) {
        Company company = Company.any(d.entities);
        Status status = company == null ? null : Status.any(company);
        final List<String> chosen = new ArrayList<String>();
        if (status != null) {
            for (AspectInstance ode : status.getAllMatchingAspects("dungeon_progression_")) {
                if (ode.value > 0) {
                    chosen.add(Actors.clean(d.gameStrings.aspectName(d.entities, ode.aspect.id)) + " "
                            + (int) ode.value);
                }
            }
        }
        if (!chosen.isEmpty()) {
            b.addLabel(ControlId.structural("odes"), new Supplier<String>() {
                @Override
                public String get() {
                    return Actors.join(chosen);
                }
            });
        }
    }

    @Override
    public void build(GraphBuilder b) {
        List<Stage> stages = Game.stages();
        if (Game.content() instanceof LegacyBrowserScreen) {
            LegacyNodes.browser(b, (LegacyBrowserScreen) Game.content(), stages.get(0).getRoot());
            return;
        }
        for (int i = 0; i < stages.size(); i++) {
            b.beginStop("stage" + i);
            Actor root = stages.get(i).getRoot();
            DungeonResultsDialog results = find(root);
            Actor odes = results == null ? null : Game.<Actor>field(results, DungeonResultsDialog.class, "odesTable");
            new ActorNodes(b, "stage" + i).emit(odes == null ? Blocks.of(root)
                    : Blocks.of(root, Collections.singletonList(odes)));
            if (odes != null) {
                odes(b, Game.<LegacyViewDependencies>field(results, DungeonResultsDialog.class, "dependencies"));
            }
        }
    }
}
