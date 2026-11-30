package com.viper.engine;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class RequestBytesTest {
    @Test void allByteValuesSurviveAndContentLengthMatches() {
        byte[] bytes=new byte[256];for(int i=0;i<256;i++)bytes[i]=(byte)i;
        String body=new String(bytes,StandardCharsets.ISO_8859_1);
        String raw=ContentLength.update("POST / HTTP/1.1\r\nContent-Length: 1\r\n\r\n"+body);
        assertTrue(raw.contains("Content-Length: 256\r\n"));
        byte[] encoded=RequestBytes.encode(raw);assertArrayEquals(bytes,java.util.Arrays.copyOfRange(encoded,encoded.length-256,encoded.length));
        assertThrows(IllegalArgumentException.class,()->RequestBytes.encode("日本語"));
    }
}
