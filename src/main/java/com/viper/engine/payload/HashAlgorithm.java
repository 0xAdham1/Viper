package com.viper.engine.payload;

/** Digest algorithms supported by the Hash processing rule. */
public enum HashAlgorithm {
    MD5("MD5"),
    SHA_1("SHA-1"),
    SHA_256("SHA-256"),
    SHA_512("SHA-512");

    private final String jcaName;

    HashAlgorithm(String jcaName) {
        this.jcaName = jcaName;
    }

    /** The algorithm name understood by {@link java.security.MessageDigest}. */
    public String jcaName() {
        return jcaName;
    }
}
