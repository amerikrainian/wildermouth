package wm.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import wm.contracts.speech.TextFilter;

class TextFilterTest {
    @Test
    void stylesAndTheirEndsAreDropped() {
        assertEquals("Deals 3 damage", TextFilter.clean("Deals [gold]3[] damage"));
        assertEquals("Deals 3 damage", TextFilter.clean("Deals [bold]3[/] damage"));
    }

    @Test
    void coloursAndLinksAreDropped() {
        assertEquals("Inflicts Bleeding", TextFilter.clean("Inflicts [#ff0000][:bleeding]Bleeding[][]"));
    }

    @Test
    void longLinkDataIsStillATag() {
        assertEquals("here", TextFilter.clean("[:a_very_long_status_effect_identifier_indeed]here[]"));
    }

    @Test
    void doubledBracketIsOneBracket() {
        assertEquals("[sic]", TextFilter.clean("[[sic]"));
    }

    @Test
    void loneBracketInProseSurvives() {
        assertEquals("a [ b\nc ] d", TextFilter.clean("a [ b\nc ] d"));
    }

    @Test
    void emptiedParenthesesGoAway() {
        assertEquals("Attack", TextFilter.clean("Attack ([icon][])"));
    }

    @Test
    void whitespaceCollapsesAndLinesStay() {
        assertEquals("one two\nthree", TextFilter.clean("  one   two \n\n three "));
    }

    @Test
    void nullIsEmpty() {
        assertEquals("", TextFilter.clean(null));
    }
}
