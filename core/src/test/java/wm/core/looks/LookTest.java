package wm.core.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.Function;

import org.junit.jupiter.api.Test;

class LookTest {
    private static final Function<String, String> WORDS = m -> m.equals("primary") ? "deep red" : m.equals("side") ? "left" : "gold";

    @Test
    void coloursAreFilledIn() {
        assertEquals("a bow with deep red cord", Look.fill("a bow with {primary} cord", WORDS));
        assertEquals("deep red and gold cloth", Look.fill("{primary} and {secondary} cloth", WORDS));
    }

    @Test
    void aSentenceStillOpensWithACapital() {
        assertEquals("The left arm is bark.", Look.fill("The {side} arm is bark.", WORDS));
        assertEquals("Bark. Deep red paint covers it.", Look.fill("Bark. {primary} paint covers it.", WORDS));
        assertEquals("deep red cloth", Look.fill("{primary} cloth", WORDS));
    }

    @Test
    void theArticleGoesWithTheColour() {
        assertEquals("a bow with an orange gem", Look.fill("a bow with a {primary} gem", m -> "orange"));
        assertEquals("a red gem", Look.fill("a {primary} gem", m -> "red"));
        assertEquals("An orange paw.", Look.fill("A {primary} paw.", m -> "orange"));
    }

    @Test
    void oneColourIsSaidOnce() {
        assertEquals("a cloak of dyed cloth", Look.fill("a cloak of {primary} and {secondary} cloth", m -> "dyed"));
        assertEquals("dyed cord and dyed feathers", Look.fill("{primary} cord and {secondary} feathers", m -> "dyed"));
    }
}
