package wm.contracts.speech;

/**
 * Cleans Wildermyth's inline markup out of text before it is spoken. FancyText
 * uses square-bracket tags: a style ([gold]), a colour ([#ffcc00]), a link
 * ([:bleeding]), and [] or [/] to end one; [[ draws one bracket. A synthesizer
 * must hear none of them.
 */
public final class TextFilter {
    private TextFilter() {
    }

    public static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        int i = 0;
        int n = raw.length();
        while (i < n) {
            char c = raw.charAt(i);
            if (c == '[') {
                if (i + 1 < n && raw.charAt(i + 1) == '[') {
                    out.append('[');
                    i += 2;
                    continue;
                }
                int close = raw.indexOf(']', i + 1);
                // A tag closes on its own line; a lone '[' in prose survives.
                if (close > i && raw.substring(i, close).indexOf('\n') < 0) {
                    i = close + 1;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
        return collapseWhitespace(stripEmptyParens(out.toString()));
    }

    // Parentheses left empty once the tags inside them are gone.
    private static String stripEmptyParens(String s) {
        return s.indexOf('(') < 0 ? s : s.replaceAll("\\(\\s*\\)", "");
    }

    private static String collapseWhitespace(String s) {
        StringBuilder out = new StringBuilder(s.length());
        boolean pendingSpace = false;
        boolean pendingNewline = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                pendingNewline = true;
            } else if (Character.isWhitespace(c)) {
                pendingSpace = true;
            } else {
                if (out.length() > 0) {
                    if (pendingNewline) {
                        out.append('\n');
                    } else if (pendingSpace) {
                        out.append(' ');
                    }
                }
                pendingSpace = false;
                pendingNewline = false;
                out.append(c);
            }
        }
        return out.toString();
    }
}
