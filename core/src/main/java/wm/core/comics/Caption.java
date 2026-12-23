package wm.core.comics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A caption with the player's own heroes in it. Heroes are marked by the role
 * they play, {leader}, or {party.1} for the second of several. {leader:face}
 * is how they look in this telling, in a word that can follow "looks".
 *
 * <p>A story gives some of its roles only when the party is large enough, and
 * then draws the panel without them. The caption does likewise: someone absent
 * is left out of a list that still has two in it, and a sentence about them is
 * left out as long as it is not the first.
 */
public final class Caption {
    private Caption() {
    }

    private static final String MARKER = "\\{\\w+(?:\\.\\d+)?\\}";
    private static final Pattern HERO = Pattern.compile("\\{(\\w+(?:\\.\\d+)?(?::face)?)\\}");
    // "{a}, {b} and {c}", whatever the language's word for "and".
    private static final Pattern LIST = Pattern.compile("(" + MARKER + "(?:, " + MARKER + ")+)(,? \\p{L}+ )(" + MARKER + ")(?!')");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+");

    /** The caption with every marker named; null when what is left would not stand by itself. */
    public static String fill(String caption, Function<String, String> nameOfRole) {
        if (caption == null) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (String sentence : SENTENCE_END.split(caption)) {
            String said = named(shortened(sentence, nameOfRole), nameOfRole);
            if (said != null) {
                out.append(out.length() == 0 ? "" : " ").append(said);
            } else if (out.length() == 0) {
                return null;
            }
        }
        return out.toString();
    }

    private static String shortened(String sentence, Function<String, String> nameOfRole) {
        Matcher m = LIST.matcher(sentence);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            List<String> here = new ArrayList<String>();
            Matcher hero = HERO.matcher(m.group());
            while (hero.find()) {
                if (nameOfRole.apply(hero.group(1)) != null) {
                    here.add(hero.group());
                }
            }
            StringBuilder list = new StringBuilder();
            for (int i = 0; i < here.size(); i++) {
                list.append(i == 0 ? "" : i < here.size() - 1 ? ", " : here.size() == 2 && m.group(2).startsWith(",")
                        ? m.group(2).substring(1) : m.group(2)).append(here.get(i));
            }
            m.appendReplacement(out, Matcher.quoteReplacement(here.size() < 2 ? m.group() : list.toString()));
        }
        return m.appendTail(out).toString();
    }

    private static String named(String sentence, Function<String, String> nameOfRole) {
        Matcher m = HERO.matcher(sentence);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String name = nameOfRole.apply(m.group(1));
            if (name == null) {
                return null;
            }
            m.appendReplacement(out, Matcher.quoteReplacement(name));
        }
        return m.appendTail(out).toString();
    }
}
