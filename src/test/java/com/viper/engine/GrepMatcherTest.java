package com.viper.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for {@link GrepMatcher} substring matching and column derivation. */
class GrepMatcherTest {

    @Test
    void blankNeedlesAreDroppedSoTheyNeverMatchEverything() {
        GrepMatcher matcher = new GrepMatcher(List.of("Welcome", "", "  "), false);
        // Only "Welcome" survives: "" is dropped, "  " is non-empty whitespace and kept.
        assertEquals(List.of("Welcome", "  "), matcher.needles());
    }

    @Test
    void emptyMatcherHasNoColumns() {
        GrepMatcher matcher = new GrepMatcher(List.of("", ""), false);
        assertTrue(matcher.isEmpty());
        assertEquals(List.of(), matcher.match("anything"));
    }

    @Test
    void matchesAreOrderedPerNeedle() {
        GrepMatcher matcher = new GrepMatcher(List.of("admin", "Invalid", "token"), false);
        List<Boolean> flags = matcher.match("HTTP/1.1 200 OK\r\n\r\nwelcome admin, here is your token");
        assertEquals(List.of(true, false, true), flags);
    }

    @Test
    void caseInsensitiveByDefault() {
        GrepMatcher matcher = new GrepMatcher(List.of("WELCOME"), false);
        assertEquals(List.of(true), matcher.match("...welcome back..."));
    }

    @Test
    void caseSensitiveWhenRequested() {
        GrepMatcher matcher = new GrepMatcher(List.of("WELCOME"), true);
        assertEquals(List.of(false), matcher.match("...welcome back..."));
        assertEquals(List.of(true), matcher.match("...WELCOME back..."));
    }

    @Test
    void nullOrEmptyResponseMatchesNothing() {
        GrepMatcher matcher = new GrepMatcher(List.of("x"), false);
        assertEquals(List.of(false), matcher.match(null));
        assertEquals(List.of(false), matcher.match(""));
        assertFalse(matcher.match("").get(0));
    }
}
