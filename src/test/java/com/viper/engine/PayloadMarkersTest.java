package com.viper.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests for the §-marker position model. */
class PayloadMarkersTest {

    @Test
    void parseDerivesBaseAndPositions() {
        // "GET /?a=§V1§&b=§V2§ HTTP/1.1"
        String marked = "GET /?a=" + '§' + "V1" + '§' + "&b=" + '§' + "V2" + '§' + " HTTP/1.1";
        PayloadMarkers.Marked m = PayloadMarkers.parse(marked);

        assertEquals("GET /?a=V1&b=V2 HTTP/1.1", m.base());
        assertEquals(2, m.positions().size());
        // V1 at [8,10), V2 at [13,15) in the stripped base.
        assertEquals(8, m.positions().get(0).startIndex());
        assertEquals(10, m.positions().get(0).endIndex());
        assertEquals(13, m.positions().get(1).startIndex());
        assertEquals(15, m.positions().get(1).endIndex());
    }

    @Test
    void positionsSpliceableByRunner() {
        String marked = "GET /?a=" + '§' + "V1" + '§' + " HTTP/1.1";
        PayloadMarkers.Marked m = PayloadMarkers.parse(marked);
        AttackConfig config = new AttackConfig(
                m.base(), m.positions(),
                List.of(new PayloadSet("s", List.of("x", "y"))),
                AttackMode.SNIPER);

        assertEquals(List.of("GET /?a=x HTTP/1.1", "GET /?a=y HTTP/1.1"),
                new AttackRunner().generateRequests(config));
    }

    @Test
    void stripRemovesMarkers() {
        String marked = "a=" + '§' + "1" + '§' + "&b=" + '§' + "2" + '§';
        assertEquals("a=1&b=2", PayloadMarkers.strip(marked));
    }

    @Test
    void wrapSelectionInsertsMarkers() {
        String text = "a=VAL";
        // wrap "VAL" at [2,5)
        assertEquals("a=" + '§' + "VAL" + '§', PayloadMarkers.wrapSelection(text, 2, 5));
        // empty selection unchanged
        assertEquals(text, PayloadMarkers.wrapSelection(text, 2, 2));
    }

    @Test
    void autoMarkWrapsEveryParameterValue() {
        String base = "POST /x?p1=v1&p2=v2\n\nc=cv";
        String marked = PayloadMarkers.autoMark(base);
        assertEquals(3, PayloadMarkers.countPositions(marked));
        // base recovered by stripping is unchanged.
        assertEquals(base, PayloadMarkers.strip(marked));
    }
}
