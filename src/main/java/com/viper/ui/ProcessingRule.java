package com.viper.ui;

import com.viper.engine.payload.EncodingScheme;
import com.viper.engine.payload.HashAlgorithm;
import com.viper.engine.payload.PayloadProcessor;
import com.viper.engine.payload.Processors;

/**
 * UI-side model of one payload processing rule: its type, its (type-specific)
 * parameters, and whether it is enabled. Bridges to the engine via
 * {@link #toProcessor()}.
 */
final class ProcessingRule {

    enum Type {
        ADD_PREFIX("Add prefix"),
        ADD_SUFFIX("Add suffix"),
        MATCH_REPLACE("Match/replace"),
        SUBSTRING("Substring"),
        ENCODE("Encode"),
        DECODE("Decode"),
        HASH("Hash"),
        SKIP_IF_MATCHES("Skip if matches regex");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    final Type type;
    boolean enabled = true;

    // Type-specific parameters (only the relevant ones are used per type).
    String text1 = "";   // prefix / suffix / regex
    String text2 = "";   // replacement
    int offset = 0;      // substring offset
    int length = 1;      // substring length
    EncodingScheme scheme = EncodingScheme.URL;
    HashAlgorithm hash = HashAlgorithm.SHA_256;

    ProcessingRule(Type type) {
        this.type = type;
    }

    /** Build the engine processor for this rule. */
    PayloadProcessor toProcessor() {
        return switch (type) {
            case ADD_PREFIX -> Processors.addPrefix(text1);
            case ADD_SUFFIX -> Processors.addSuffix(text1);
            case MATCH_REPLACE -> Processors.matchReplace(text1, text2);
            case SUBSTRING -> Processors.substring(offset, length);
            case ENCODE -> Processors.encode(scheme);
            case DECODE -> Processors.decode(scheme);
            case HASH -> Processors.hash(hash);
            case SKIP_IF_MATCHES -> Processors.skipIfMatches(text1);
        };
    }

    /** Human-readable one-liner shown in the rules list. */
    String describe() {
        String detail = switch (type) {
            case ADD_PREFIX -> "\"" + text1 + "\"";
            case ADD_SUFFIX -> "\"" + text1 + "\"";
            case MATCH_REPLACE -> "/" + text1 + "/ -> \"" + text2 + "\"";
            case SUBSTRING -> "from " + offset + ", length " + length;
            case ENCODE -> scheme.name();
            case DECODE -> scheme.name();
            case HASH -> hash.name();
            case SKIP_IF_MATCHES -> "/" + text1 + "/";
        };
        return (enabled ? "☑ " : "☐ ") + type + ": " + detail;
    }

    @Override
    public String toString() {
        return describe();
    }
}
