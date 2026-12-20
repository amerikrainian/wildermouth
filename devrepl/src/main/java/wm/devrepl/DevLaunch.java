package wm.devrepl;

import java.lang.reflect.Field;

/**
 * The dev launch's main class, never shipped. The sandbox runs without Steam
 * (a test must not unlock achievements on a real account), so the game cannot
 * ask it which DLC the account owns and answers no. {@code -Dwm.dev.dlc=1}
 * answers yes for it, on a machine whose owner has bought both.
 */
public final class DevLaunch {
    private DevLaunch() {
    }

    public static void main(String[] args) throws Exception {
        if ("1".equals(System.getProperty("wm.dev.dlc"))) {
            Class<?> data = Class.forName("com.worldwalkergames.legacy.server.context.ServerDataContext");
            for (String flag : new String[] {"isDLCInstalledOmenroad", "isDLCInstalledArmorsAndSkins"}) {
                Field f = data.getDeclaredField(flag);
                f.setAccessible(true);
                f.set(null, Boolean.TRUE);
            }
        }
        Class.forName("com.worldwalkergames.legacy.LegacyDesktop").getMethod("main", String[].class)
                .invoke(null, (Object) args);
    }
}
