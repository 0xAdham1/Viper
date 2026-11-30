package com.viper.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for {@link AttackRunner} request generation across all four modes.
 *
 * <p>Base request: {@code "GET /?a=VAL1&b=VAL2 HTTP/1.1"}. The markers VAL1 and
 * VAL2 sit at the half-open ranges (8, 12) and (15, 19):
 *
 * <pre>
 * index: 0123456789...
 *        GET /?a=VAL1&b=VAL2 HTTP/1.1
 *                ^^^^   ^^^^
 *                8..12  15..19
 * </pre>
 *
 * These tests assert on the exact generated request strings, not just the
 * request count, so that a wrong offset (which leaves the count correct but the
 * substitution malformed) is caught.
 */
class AttackRunnerTest {

    private static final String BASE = "GET /?a=VAL1&b=VAL2 HTTP/1.1";
    private static final PayloadPosition POS_A = new PayloadPosition(8, 12);
    private static final PayloadPosition POS_B = new PayloadPosition(15, 19);

    private final AttackRunner runner = new AttackRunner();

    @Test
    void sniperVariesOnePositionAtATime() {
        AttackConfig config = new AttackConfig(
                BASE,
                List.of(POS_A, POS_B),
                List.of(new PayloadSet("nums", List.of("p1", "p2", "p3"))),
                AttackMode.SNIPER);

        List<String> requests = runner.generateRequests(config);

        // 2 positions * 3 payloads = 6 requests.
        assertEquals(6, requests.size());
        // First: position A replaced, B left as its original base value.
        assertEquals("GET /?a=p1&b=VAL2 HTTP/1.1", requests.get(0));
        assertEquals("GET /?a=p2&b=VAL2 HTTP/1.1", requests.get(1));
        assertEquals("GET /?a=p3&b=VAL2 HTTP/1.1", requests.get(2));
        // Then: position B replaced, A left as its original base value.
        assertEquals("GET /?a=VAL1&b=p1 HTTP/1.1", requests.get(3));
        assertEquals("GET /?a=VAL1&b=p2 HTTP/1.1", requests.get(4));
        assertEquals("GET /?a=VAL1&b=p3 HTTP/1.1", requests.get(5));
    }

    @Test
    void batteringRamPutsSamePayloadInEveryPosition() {
        AttackConfig config = new AttackConfig(
                BASE,
                List.of(POS_A, POS_B),
                List.of(new PayloadSet("nums", List.of("x", "y"))),
                AttackMode.BATTERING_RAM);

        List<String> requests = runner.generateRequests(config);

        // 2 payloads = 2 requests; each payload fills both positions.
        assertEquals(2, requests.size());
        assertEquals("GET /?a=x&b=x HTTP/1.1", requests.get(0));
        assertEquals("GET /?a=y&b=y HTTP/1.1", requests.get(1));
    }

    @Test
    void pitchforkAdvancesSetsInLockstep() {
        AttackConfig config = new AttackConfig(
                BASE,
                List.of(POS_A, POS_B),
                List.of(
                        new PayloadSet("users", List.of("u1", "u2")),
                        new PayloadSet("passes", List.of("p1", "p2"))),
                AttackMode.PITCHFORK);

        List<String> requests = runner.generateRequests(config);

        // Lockstep over parallel sets of length 2 = 2 requests.
        assertEquals(2, requests.size());
        assertEquals("GET /?a=u1&b=p1 HTTP/1.1", requests.get(0));
        assertEquals("GET /?a=u2&b=p2 HTTP/1.1", requests.get(1));
    }

    @Test
    void pitchforkStopsAtShortestSet() {
        AttackConfig config = new AttackConfig(
                BASE,
                List.of(POS_A, POS_B),
                List.of(
                        new PayloadSet("users", List.of("u1", "u2", "u3")),
                        new PayloadSet("passes", List.of("p1", "p2"))),
                AttackMode.PITCHFORK);

        List<String> requests = runner.generateRequests(config);

        // min(3, 2) = 2 requests; the extra "u3" is never used.
        assertEquals(2, requests.size());
        assertEquals("GET /?a=u1&b=p1 HTTP/1.1", requests.get(0));
        assertEquals("GET /?a=u2&b=p2 HTTP/1.1", requests.get(1));
    }

    @Test
    void clusterBombGeneratesCartesianProduct() {
        AttackConfig config = new AttackConfig(
                BASE,
                List.of(POS_A, POS_B),
                List.of(
                        new PayloadSet("letters", List.of("A", "B")),
                        new PayloadSet("digits", List.of("1", "2", "3"))),
                AttackMode.CLUSTER_BOMB);

        List<String> requests = runner.generateRequests(config);

        // 2 * 3 = 6 requests; the last position (B) varies fastest.
        assertEquals(6, requests.size());
        assertEquals("GET /?a=A&b=1 HTTP/1.1", requests.get(0));
        assertEquals("GET /?a=A&b=2 HTTP/1.1", requests.get(1));
        assertEquals("GET /?a=A&b=3 HTTP/1.1", requests.get(2));
        assertEquals("GET /?a=B&b=1 HTTP/1.1", requests.get(3));
        assertEquals("GET /?a=B&b=2 HTTP/1.1", requests.get(4));
        assertEquals("GET /?a=B&b=3 HTTP/1.1", requests.get(5));
    }
}
