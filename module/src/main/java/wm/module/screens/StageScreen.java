package wm.module.screens;

import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Stage;
import com.worldwalkergames.legacy.game.mission.ui.MissionScreen;
import com.worldwalkergames.legacy.ui.CampaignScreen;

import wm.core.graph.GraphBuilder;
import wm.core.nav.AccessScreen;
import wm.module.Game;

/** Whatever the game's current screen draws on its own stage, where no screen of ours reads it. */
public final class StageScreen extends AccessScreen {
    @Override
    public String key() {
        return "stage";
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
    public Object occasion() {
        return Game.content();
    }

    @Override
    public void build(GraphBuilder b) {
        List<Stage> stages = Game.stages();
        for (int i = 0; i < stages.size(); i++) {
            b.beginStop("stage" + i);
            new ActorNodes(b, "stage" + i).emit(stages.get(i).getRoot());
        }
    }
}
