package wm.module.screens;

import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Stage;
import com.worldwalkergames.legacy.game.mission.ui.MissionScreen;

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
        // A mission is the battle screen's from its first frame, before there is a map to read.
        return Game.content() != null && !(Game.content() instanceof MissionScreen) && !Game.stages().isEmpty();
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
