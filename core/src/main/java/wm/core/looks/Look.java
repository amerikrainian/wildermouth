package wm.core.looks;

import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A written description of a thing with this one's own colours in it. They are
 * marked {primary}, {secondary}, {hair}, {skin}, {trim} and {side}, each before
 * the thing it is said of.
 */
public final class Look {
    private Look() {
    }

    private static final Pattern MARKER = Pattern.compile("(?:\\b([Aa]) )?\\{(\\w+)\\}");
    // "{primary} and {secondary} cloth" on someone whose two colours are one.
    private static final Pattern TWICE = Pattern.compile("\\{(\\w+)\\}( \\p{L}+ )\\{(\\w+)\\}");

    /** Every marker said as word gives it, whatever comes first with a capital. */
    public static String fill(String text, Function<String, String> word) {
        if (text == null) {
            return null;
        }
        Matcher twice = TWICE.matcher(text);
        StringBuffer once = new StringBuffer();
        while (twice.find()) {
            boolean same = word.apply(twice.group(1)).equals(word.apply(twice.group(3)));
            twice.appendReplacement(once, Matcher.quoteReplacement(same ? "{" + twice.group(1) + "}" : twice.group()));
        }
        twice.appendTail(once);
        Matcher m = MARKER.matcher(once.toString());
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String said = word.apply(m.group(2));
            if (m.group(1) != null) { // "a {primary} stone": a red one, an orange one
                m.appendReplacement(out, Matcher.quoteReplacement(m.group(1)
                        + ("aeiou".indexOf(Character.toLowerCase(said.charAt(0))) >= 0 ? "n " : " ") + said));
                continue;
            }
            boolean opens = once.substring(0, m.start()).trim().isEmpty() && Character.isUpperCase(text.trim().charAt(0))
                    || once.substring(0, m.start()).endsWith(". ");
            m.appendReplacement(out, Matcher.quoteReplacement(opens ? capital(said) : said));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static String capital(String said) {
        return said == null || said.isEmpty() ? said : Character.toUpperCase(said.charAt(0)) + said.substring(1);
    }

    /** A picture's name without its folder: what descriptions of art are kept under. */
    public static String file(String picture) {
        return picture.substring(picture.lastIndexOf('/') + 1);
    }
}
