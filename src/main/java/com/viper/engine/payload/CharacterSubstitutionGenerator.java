package com.viper.engine.payload;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * For each base item, emits every variant produced by independently choosing, at
 * each substitutable character, either the original character or its replacement
 * (e.g. {@code e->3}, {@code a->@}). An item with {@code k} substitutable
 * positions yields {@code 2^k} variants.
 */
public final class CharacterSubstitutionGenerator implements PayloadGenerator {

    private final List<String> items;
    private final Map<Character, Character> substitutions;

    public CharacterSubstitutionGenerator(List<String> items,
                                          Map<Character, Character> substitutions) {
        this.items = List.copyOf(items);
        this.substitutions = new LinkedHashMap<>(substitutions);
    }

    @Override public Iterator<String> iterator() {
        return new Iterator<>() {
            int item;
            java.math.BigInteger mask=java.math.BigInteger.ZERO;
            public boolean hasNext(){return item<items.size();}
            public String next(){
                if(!hasNext())throw new NoSuchElementException();
                char[] chars=items.get(item).toCharArray(); int bit=0;
                for(int i=0;i<chars.length;i++) if(substitutions.containsKey(chars[i])) {
                    if(mask.testBit(bit))chars[i]=substitutions.get(chars[i]); bit++;
                }
                mask=mask.add(java.math.BigInteger.ONE);
                if(mask.bitLength()>bit){item++;mask=java.math.BigInteger.ZERO;}
                return new String(chars);
            }
        };
    }

    @Override
    public long estimatedCount() {
        long total = 0;
        for (String item : items) {
            int subs = 0;
            for (int i = 0; i < item.length(); i++) {
                if (substitutions.containsKey(item.charAt(i))) {
                    subs++;
                }
            }
            if (subs >= 62) {
                return Long.MAX_VALUE;
            }
            total += 1L << subs;
            if (total < 0) {
                return Long.MAX_VALUE;
            }
        }
        return total;
    }
}
