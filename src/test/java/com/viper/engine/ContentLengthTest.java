package com.viper.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for Content-Length recomputation after payload splicing. */
class ContentLengthTest {

    // A base POST whose body ("q=cat", 5 bytes) matches its Content-Length.
    private static String post(String body, int contentLength) {
        return "POST /search HTTP/1.1\r\n"
                + "Host: example.com\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\n"
                + "Content-Length: " + contentLength + "\r\n"
                + "\r\n"
                + body;
    }

    @Test
    void payloadThatLengthensBodyUpdatesContentLength() {
        // Base body "q=cat" (5). A longer payload makes the body "q=elephant" (10).
        String spliced = post("q=elephant", 5);  // header still says 5 (stale)
        String fixed = ContentLength.update(spliced);

        assertTrue(fixed.contains("Content-Length: 10"),
                "Content-Length should match the new 10-byte body, was: " + fixed);
        assertEquals("q=elephant", fixed.substring(fixed.indexOf("\r\n\r\n") + 4));
    }

    @Test
    void payloadThatShortensBodyUpdatesContentLength() {
        String spliced = post("q=hi", 5);  // shorter body, stale header
        String fixed = ContentLength.update(spliced);
        assertTrue(fixed.contains("Content-Length: 4"), fixed);
    }

    @Test
    void generatedRequestGetsCorrectContentLengthEndToEnd() {
        // Splice via the real runner, then normalise: header must match the body.
        String base = post("q=VAL", 5);  // VAL marks the position
        int start = base.indexOf("q=") + 2;
        AttackConfig config = new AttackConfig(
                base,
                List.of(new PayloadPosition(start, start + 3)),  // "VAL"
                List.of(new PayloadSet("s", List.of("elephant"))),
                AttackMode.SNIPER);

        String generated = new AttackRunner().generateRequests(config).get(0);
        String fixed = ContentLength.update(generated);

        String body = fixed.substring(fixed.indexOf("\r\n\r\n") + 4);
        assertEquals("q=elephant", body);
        assertTrue(fixed.contains("Content-Length: " + body.length()), fixed);
    }

    @Test
    void bodylessRequestIsUnchanged() {
        String get = "GET /?a=1 HTTP/1.1\r\nHost: example.com\r\n\r\n";
        assertEquals(get, ContentLength.update(get));
    }

    @Test
    void requestWithoutContentLengthHeaderIsUnchanged() {
        String req = "POST /x HTTP/1.1\r\nHost: example.com\r\n\r\nq=cat";
        assertEquals(req, ContentLength.update(req));
    }
}
