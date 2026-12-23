package wm.core.comics;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * What a comic panel's caption is kept under: a digest of what the panel draws,
 * as its author wrote it. The mod and the caption tools both ask here, so a
 * caption finds its panel whichever comic or mod the panel comes from.
 *
 * <p>Only authored fields count. The game writes others as it lays a panel out
 * (who plays a role, the face a line of dialogue asks for, translated name
 * tags), and those would change the key from one telling to the next. Fields
 * are read by name because core does not know the game's classes.
 */
public final class PanelKey {
    private PanelKey() {
    }

    private static final String[] PANEL = {"bg", "bgAuto", "bgNighttime"};
    private static final String[] SLOT = {"role", "roleIndex", "assetSpec", "form", "facing", "focus", "size",
            "drawDepth", "preTransformation"};
    private static final String[] BONE = {"rotate", "scaleX", "scaleY"};

    /** Sixteen hex digits for a ComicPanel; throws when the game no longer has the fields. */
    public static String of(Object panel) throws ReflectiveOperationException {
        StringBuilder s = new StringBuilder();
        add(s, panel, PANEL);
        for (Object slot : (Iterable<?>) read(panel, "actorSlots")) {
            s.append('\n');
            if (slot == null) {
                continue;
            }
            add(s, slot, SLOT);
            Object anchor = read(slot, "anchor");
            if (anchor != null) {
                add(s, anchor, "x", "y");
            }
            for (String bone : new String[] {"head", "neck", "foot"}) {
                Object mutator = read(slot, bone);
                s.append(bone.charAt(0));
                if (mutator != null) {
                    add(s, mutator, BONE);
                }
            }
        }
        return digest(s.toString());
    }

    private static void add(StringBuilder s, Object from, String... fields) throws ReflectiveOperationException {
        for (String name : fields) {
            Object value = read(from, name);
            // Thousandths: a float's own words differ between the Java the game ships and a newer one.
            s.append(value == null ? "-" : value instanceof Float ? String.valueOf(Math.round((Float) value * 1000f))
                    : value instanceof Enum ? ((Enum<?>) value).name() : value.toString()).append('|');
        }
    }

    private static Object read(Object from, String name) throws ReflectiveOperationException {
        Field f = from.getClass().getField(name);
        f.setAccessible(true);
        return f.get(from);
    }

    private static String digest(String s) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
