package com.viper.engine.payload;

import com.viper.engine.AttackConfig;
import com.viper.engine.AttackMode;
import com.viper.engine.AttackRunner;
import com.viper.engine.PayloadPosition;
import com.viper.engine.PayloadSet;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Output tests for the 10 new payload generators. */
class NewPayloadGeneratorsTest {

    private static List<String> collect(PayloadGenerator generator) {
        List<String> out = new java.util.ArrayList<>();
        generator.iterator().forEachRemaining(out::add);
        return out;
    }

    @Test
    void customIteratorProductWithSeparators() {
        CustomIteratorGenerator gen = new CustomIteratorGenerator(
                List.of(List.of("a", "b"), List.of("1", "2")),
                List.of("", "-"));  // separator "-" precedes position 2
        assertEquals(List.of("a-1", "a-2", "b-1", "b-2"), collect(gen));
        assertEquals(4, gen.estimatedCount());
    }

    @Test
    void caseModificationUpperDedupes() {
        CaseModificationGenerator gen = new CaseModificationGenerator(
                List.of("aB", "ab", "Cd"), CaseModificationGenerator.Mode.TO_UPPER);
        assertEquals(List.of("AB", "CD"), collect(gen));
    }

    @Test
    void caseModificationPropername() {
        CaseModificationGenerator gen = new CaseModificationGenerator(
                List.of("fOO"), CaseModificationGenerator.Mode.TO_PROPERNAME);
        assertEquals(List.of("Foo"), collect(gen));
    }

    @Test
    void illegalUnicodeOverlongSlash() {
        // Classic overlong encoding of '/' (0x2F) in 2 bytes is C0 AF.
        byte[] bytes = IllegalUnicodeGenerator.overlong(0x2F, 2);
        assertEquals((byte) 0xC0, bytes[0]);
        assertEquals((byte) 0xAF, bytes[1]);

        IllegalUnicodeGenerator gen = new IllegalUnicodeGenerator(
                List.of("a/b"), '/', 0x2F, 2, false, true);
        assertEquals(List.of("a%C0%AFb"), collect(gen));
    }

    @Test
    void characterBlocksRepeats() {
        CharacterBlocksGenerator gen = new CharacterBlocksGenerator("AB", 2, 6, 2);
        assertEquals(List.of("AB", "ABAB", "ABABAB"), collect(gen));
        assertEquals(3, gen.estimatedCount());
    }

    @Test
    void nullPayloadsFixedCount() {
        NullPayloadsGenerator gen = new NullPayloadsGenerator(3, false);
        assertEquals(List.of("", "", ""), collect(gen));
        assertEquals(3, gen.estimatedCount());
    }

    @Test
    void nullPayloadsIndefiniteIsCapped() {
        NullPayloadsGenerator gen = new NullPayloadsGenerator(0, true);
        assertEquals(NullPayloadsGenerator.INDEFINITE_CAP, gen.estimatedCount());
    }

    @Test
    void characterFrobberIncrementsEachPosition() {
        CharacterFrobberGenerator gen = new CharacterFrobberGenerator(List.of("Ab"));
        // 'A'->'B' then 'b'->'c'
        assertEquals(List.of("Bb", "Ac"), collect(gen));
        assertEquals(2, gen.estimatedCount());
    }

    @Test
    void bitFlipperFlipsEachBit() {
        BitFlipperGenerator gen = new BitFlipperGenerator("A", BitFlipperGenerator.Format.ASCII_HEX);
        List<String> out = collect(gen);
        assertEquals(8, out.size());
        // 'A' = 0x41; flipping bit0 -> 0x40, bit1 -> 0x43, bit2 -> 0x45.
        assertEquals("40", out.get(0));
        assertEquals("43", out.get(1));
        assertEquals("45", out.get(2));
    }

    @Test
    void usernameGeneratorDerivesSchemes() {
        UsernameGeneratorGenerator gen = new UsernameGeneratorGenerator(
                List.of("John Smith"), 20);
        List<String> out = collect(gen);
        assertTrue(out.contains("john"), out.toString());
        assertTrue(out.contains("smith"), out.toString());
        assertTrue(out.contains("jsmith"), out.toString());
        assertTrue(out.contains("john.smith"), out.toString());
    }

    @Test
    void ecbBlockShufflerPermutesBlocks() {
        EcbBlockShufflerGenerator gen = new EcbBlockShufflerGenerator(
                "AABB", 2, EcbBlockShufflerGenerator.Format.LITERAL, List.of());
        assertEquals(List.of("AABB", "BBAA"), collect(gen));
        assertEquals(2, gen.estimatedCount());
    }

    @Test
    void copyOtherPayloadMirrorsSourcePositionInClusterBomb() {
        // base "x=11&y=22": position0 = "11" (2,4), position1 = "22" (7,9)
        String base = "x=11&y=22";
        AttackConfig config = new AttackConfig(
                base,
                List.of(new PayloadPosition(2, 4), new PayloadPosition(7, 9)),
                List.of(
                        new PayloadSet("p0", List.of("a", "b")),
                        new PayloadSet("p1",
                                new CopyOtherPayloadGenerator(0), List.of(), "")),
                AttackMode.CLUSTER_BOMB);

        // Position 1 copies position 0, so it adds no dimension: 2 requests, mirrored.
        assertEquals(List.of("x=a&y=a", "x=b&y=b"),
                new AttackRunner().generateRequests(config));
    }
}
