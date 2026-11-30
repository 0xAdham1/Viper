package com.viper.engine;
import java.util.Locale;
/** Explicit metadata match, never an equivalence or safety classification. */
public record HideRule(int status, String contentType, int minimumLength, int maximumLength) {
    public HideRule {
        if(status<100 || status>599 || minimumLength<0 || maximumLength<minimumLength)
            throw new IllegalArgumentException("Use status 100–599 and a non-negative, ordered length range");
        contentType=normalize(contentType);
    }
    public static String normalize(String value) {
        return value == null ? "" : value.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
    }
    public boolean matches(AttackResult r) {
        return r.outcome()==AttackResult.Outcome.COMPLETED && r.statusCode()==status
            && normalize(r.contentType()).equals(contentType)
            && r.responseLength()>=minimumLength && r.responseLength()<=maximumLength;
    }
    @Override public String toString() { return status+" / "+(contentType.isEmpty()?"(no content type)":contentType)+" / "+minimumLength+"–"+maximumLength+" bytes"; }
}
