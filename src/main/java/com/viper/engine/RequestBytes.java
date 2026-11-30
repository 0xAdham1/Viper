package com.viper.engine;
import java.nio.charset.StandardCharsets;
/** Raw editor strings map one character to one byte, matching Burp's byte-string convention. */
public final class RequestBytes {
    private RequestBytes() {}
    public static byte[] encode(String raw) {
        for(int i=0;i<raw.length();i++) if(raw.charAt(i)>255)
            throw new IllegalArgumentException("Request contains Unicode outside the byte range at character "+i+"; encode the payload explicitly (for example URL-encode UTF-8) before sending");
        return raw.getBytes(StandardCharsets.ISO_8859_1);
    }
}
