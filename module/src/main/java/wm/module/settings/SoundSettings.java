package wm.module.settings;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

import wm.core.settings.BoolSetting;
import wm.core.settings.CategorySetting;
import wm.core.settings.ChoiceSetting;
import wm.core.settings.IntSetting;
import wm.core.settings.Setting;
import wm.core.settings.VolumeSetting;
import wm.core.sound.Cue;

/** The board's sounds: when they play, where they are heard from and how loud each is. A page of the menu's own. */
public final class SoundSettings {
    public static final String CENTRE = "centre";
    public static final String HERO = "hero";

    public final CategorySetting page;
    public final BoolSetting enabled;
    public final BoolSetting onMap;
    /** Quiet from one tile to another like it. */
    public final BoolSetting onChange;
    public final ChoiceSetting heardFrom;
    public final IntSetting width;
    public final IntSetting fade;
    public final IntSetting unseen;
    public final VolumeSetting master;
    private final Map<Cue, VolumeSetting> volumes = new EnumMap<Cue, VolumeSetting>(Cue.class);

    SoundSettings(CategorySetting root) {
        page = root.add(new CategorySetting("sounds", Setting.loc("sounds")));
        page.hidden = true; // opened from the hub
        page.resettable = true;
        enabled = put(page, new BoolSetting("enabled", Setting.loc("sounds.enabled"), true));
        onMap = put(page, new BoolSetting("map", Setting.loc("sounds.map"), true));
        onChange = put(page, new BoolSetting("on_change", Setting.loc("sounds.on_change"), false));
        heardFrom = put(page, new ChoiceSetting("heard_from", Setting.loc("sounds.heard_from"), Arrays.asList(
                new ChoiceSetting.Option(CENTRE, Setting.loc("sounds.heard_from.centre")),
                new ChoiceSetting.Option(HERO, Setting.loc("sounds.heard_from.hero"))), CENTRE));
        width = put(page, percent("width", 100));
        fade = put(page, percent("fade", 50));
        unseen = put(page, percent("unseen", 60));
        CategorySetting all = put(page, new CategorySetting("volumes", Setting.loc("sounds.volumes")));
        all.resettable = true;
        master = put(all, new VolumeSetting("master", Setting.loc("sounds.master"), null));
        CategorySetting ofMap = put(page, new CategorySetting("map_volumes", Setting.loc("sounds.map_volumes")));
        ofMap.resettable = true;
        for (Cue cue : Cue.values()) {
            volumes.put(cue, put(cue.group.ofMap() ? ofMap : all, new VolumeSetting(cue.id, Setting.loc("sound." + cue.id), master)));
        }
    }

    private static IntSetting percent(String key, int value) {
        IntSetting s = new IntSetting(key, Setting.loc("sounds." + key), value, 0, 100, 10);
        s.percent = true;
        return s;
    }

    // In the order they are made, not the alphabet's.
    private static <T extends Setting> T put(CategorySetting page, T setting) {
        setting.sortPriority = page.children().size();
        return page.add(setting);
    }

    public VolumeSetting volume(Cue cue) {
        return volumes.get(cue);
    }

    /** Whether a tile's sound is played at all. */
    public boolean plays(Cue cue) {
        return enabled.get() && volume(cue).get() > 0;
    }

    /** The sound a volume is of, or null. */
    public Cue cue(Setting volume) {
        for (Map.Entry<Cue, VolumeSetting> e : volumes.entrySet()) {
            if (e.getValue() == volume) {
                return e.getKey();
            }
        }
        return null;
    }

    /** The locale key of what one of these stands for; null for any other setting. */
    public String about(Setting s) {
        Cue cue = cue(s);
        return cue != null ? "sound." + cue.id + ".about"
                : s == master || s == width || s == fade || s == unseen ? "sounds." + s.key + ".about" : null;
    }
}
