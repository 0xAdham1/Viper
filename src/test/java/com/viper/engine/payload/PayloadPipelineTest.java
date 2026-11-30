package com.viper.engine.payload;

import com.viper.engine.AttackConfig;
import com.viper.engine.AttackMode;
import com.viper.engine.AttackRunner;
import com.viper.engine.PayloadPosition;
import com.viper.engine.PayloadSet;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for the typed payload generators, processors, and their wiring into the runner. */
class PayloadPipelineTest {

    private static List<String> collect(PayloadGenerator generator) {
        List<String> out = new java.util.ArrayList<>();
        generator.iterator().forEachRemaining(out::add);
        return out;
    }

    @Test
    void numbersSequentialWithPadding() {
        NumbersGenerator gen = new NumbersGenerator(
                NumbersGenerator.Mode.SEQUENTIAL,
                BigDecimal.ONE, BigDecimal.valueOf(3), BigDecimal.ONE,
                NumbersGenerator.Base.DECIMAL, 3, 0);
        assertEquals(List.of("001", "002", "003"), collect(gen));
        assertEquals(3, gen.estimatedCount());
    }

    @Test
    void numbersHex() {
        NumbersGenerator gen = new NumbersGenerator(
                NumbersGenerator.Mode.SEQUENTIAL,
                BigDecimal.valueOf(10), BigDecimal.valueOf(12), BigDecimal.ONE,
                NumbersGenerator.Base.HEX, 0, 0);
        assertEquals(List.of("a", "b", "c"), collect(gen));
    }

    @Test
    void datesRange() {
        DatesGenerator gen = new DatesGenerator(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 3), 1,
                DatesGenerator.Unit.DAYS, "yyyy-MM-dd");
        assertEquals(List.of("2026-01-01", "2026-01-02", "2026-01-03"), collect(gen));
    }

    @Test
    void bruteForcerAllCombinations() {
        BruteForcerGenerator gen = new BruteForcerGenerator("ab", 1, 2);
        assertEquals(List.of("a", "b", "aa", "ab", "ba", "bb"), collect(gen));
        assertEquals(6, gen.estimatedCount());
    }

    @Test
    void characterSubstitutionVariants() {
        CharacterSubstitutionGenerator gen = new CharacterSubstitutionGenerator(
                List.of("ea"), Map.of('e', '3', 'a', '@'));
        // 2 substitutable chars -> 4 variants (original/substituted per position).
        assertEquals(List.of("ea", "3a", "e@", "3@"), collect(gen));
    }

    @Test
    void processorsPrefixSuffixAndSkip() {
        PayloadSet set = new PayloadSet(
                "s",
                new SimpleListGenerator(List.of("cat", "dog", "cobra")),
                List.of(
                        Processors.addPrefix("x-"),
                        Processors.addSuffix("-y"),
                        Processors.skipIfMatches("dog")),
                "");
        // "dog" is dropped by skipIfMatches; others get prefix + suffix.
        assertEquals(List.of("x-cat-y", "x-cobra-y"), set.resolve());
    }

    @Test
    void processorsEncodeHashSubstring() {
        assertEquals("YWJj", Processors.encode(EncodingScheme.BASE64).process("abc"));
        assertEquals("616263", Processors.encode(EncodingScheme.ASCII_HEX).process("abc"));
        assertEquals("abc", Processors.decode(EncodingScheme.BASE64).process("YWJj"));
        assertEquals("bc", Processors.substring(1, 2).process("abcd"));
        // Known MD5 of "abc".
        assertEquals("900150983cd24fb0d6963f7d28e17f72",
                Processors.hash(HashAlgorithm.MD5).process("abc"));
    }

    @Test
    void finalUrlEncodeOnlySpecifiedChars() {
        PayloadSet set = new PayloadSet(
                "s",
                new SimpleListGenerator(List.of("a b&c")),
                List.of(),
                " &");  // encode space and ampersand only
        assertEquals(List.of("a%20b%26c"), set.resolve());
    }

    @Test
    void runnerUsesTypedGeneratorWithProcessing() {
        // Numbers 1..2, prefixed "id", spliced into a sniper position.
        String base = "GET /?a=VAL1 HTTP/1.1";  // VAL1 at (8,12)
        PayloadSet set = new PayloadSet(
                "nums",
                new NumbersGenerator(NumbersGenerator.Mode.SEQUENTIAL,
                        BigDecimal.ONE, BigDecimal.valueOf(2), BigDecimal.ONE,
                        NumbersGenerator.Base.DECIMAL, 0, 0),
                List.of(Processors.addPrefix("id")),
                "");
        AttackConfig config = new AttackConfig(
                base, List.of(new PayloadPosition(8, 12)), List.of(set), AttackMode.SNIPER);

        List<String> requests = new AttackRunner().generateRequests(config);
        assertEquals(List.of(
                "GET /?a=id1 HTTP/1.1",
                "GET /?a=id2 HTTP/1.1"), requests);
    }

    @Test
    void capBoundsRequestCount() {
        String base = "GET /?a=VAL1 HTTP/1.1";
        PayloadSet set = new PayloadSet(
                "brute",
                new BruteForcerGenerator("abc", 1, 5),  // 3+9+27+... large
                List.of(),
                "");
        AttackConfig config = new AttackConfig(
                base, List.of(new PayloadPosition(8, 12)), List.of(set), AttackMode.SNIPER);

        List<String> requests = new AttackRunner().generateRequests(config, 10);
        assertEquals(10, requests.size());
        assertTrue(requests.get(0).startsWith("GET /?a=a"));
    }
}
