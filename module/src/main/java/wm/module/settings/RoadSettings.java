package wm.module.settings;

import wm.core.settings.BoolSetting;
import wm.core.settings.CategorySetting;
import wm.core.settings.Setting;

/** How the cursor that looks over the Omenroad goes. */
public final class RoadSettings {
    /** On past every stop that is no choice. */
    public final BoolSetting follow;
    public final BoolSetting followBack;
    /** Name the stops run past on the way back. */
    public final BoolSetting tellBack;

    RoadSettings(CategorySetting root) {
        CategorySetting road = root.add(new CategorySetting("road", Setting.loc("settings.road")));
        follow = road.add(new BoolSetting("follow", Setting.loc("settings.road.follow"), false));
        followBack = road.add(new BoolSetting("follow_back", Setting.loc("settings.road.follow_back"), false));
        tellBack = road.add(new BoolSetting("tell_back", Setting.loc("settings.road.tell_back"), true));
    }
}
