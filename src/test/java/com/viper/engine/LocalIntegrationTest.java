package com.viper.engine;
import com.viper.fixture.LocalFixture;
import org.junit.jupiter.api.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
class LocalIntegrationTest {
    @Test void fixtureEndpointsAndExactBytes() throws Exception {
        try(var f=new LocalFixture(0);var client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()) {
            byte[] data={0,1,127,(byte)255};
            var response=client.send(HttpRequest.newBuilder(f.uri("/echo")).header("X-Viper","fixture").POST(HttpRequest.BodyPublishers.ofByteArray(data)).build(),HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200,response.statusCode());var received=f.received.poll(5,TimeUnit.SECONDS);
            assertArrayEquals(data,received.body());assertEquals("POST",received.method());assertEquals(List.of("4"),received.headers().get("Content-length"));
            for(String path:List.of("/status?code=418&size=123&type=application%2Fjson","/429","/unicode","/binary","/large","/redirect")) {
                var r=client.send(HttpRequest.newBuilder(f.uri(path)).build(),HttpResponse.BodyHandlers.ofByteArray());
                if(path.startsWith("/status")){assertEquals(418,r.statusCode());assertEquals(123,r.body().length);assertEquals("application/json",r.headers().firstValue("Content-Type").orElseThrow());}
                if(path.equals("/429")){assertEquals(429,r.statusCode());assertEquals("2",r.headers().firstValue("Retry-After").orElseThrow());}
                if(path.equals("/unicode"))assertTrue(new String(r.body(),StandardCharsets.UTF_8).contains("🐍"));
                if(path.equals("/binary"))assertEquals(256,r.body().length);
                if(path.equals("/large"))assertEquals(2*1024*1024,r.body().length);
                if(path.equals("/redirect"))assertEquals(302,r.statusCode());
            }
            assertThrows(java.io.IOException.class,()->client.send(HttpRequest.newBuilder(f.uri("/disconnect")).POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.discarding()));
            var delayed=client.sendAsync(HttpRequest.newBuilder(f.uri("/delay")).build(),HttpResponse.BodyHandlers.ofString());
            assertTrue(f.delayEntered.await(5,TimeUnit.SECONDS));assertFalse(delayed.isDone());f.releaseDelay.countDown();assertEquals("released",delayed.get(5,TimeUnit.SECONDS).body());
        }
    }
    @Test void allAttackModesReachLoopbackWithExactPayloads() throws Exception {
        for(var mode:AttackMode.values()) try(var f=new LocalFixture(0);var client=HttpClient.newHttpClient()) {
            var c=new AttackConfig("/record?a=A&b=B",List.of(new PayloadPosition(10,11),new PayloadPosition(14,15)),
                List.of(new PayloadSet("a",List.of("x","y")),new PayloadSet("b",List.of("1","2","3"))),mode);
            // Use positions obtained from markers to avoid assumptions about offsets.
            var marked=PayloadMarkers.parse("/record?a=§A§&b=§B§");
            c=new AttackConfig(marked.base(),marked.positions(),c.payloadSets(),mode);
            List<String> expected=switch(mode){
                case SNIPER -> List.of("/record?a=x&b=B","/record?a=y&b=B","/record?a=A&b=x","/record?a=A&b=y");
                case BATTERING_RAM -> List.of("/record?a=x&b=x","/record?a=y&b=y");
                case PITCHFORK -> List.of("/record?a=x&b=1","/record?a=y&b=2");
                case CLUSTER_BOMB -> List.of("/record?a=x&b=1","/record?a=x&b=2","/record?a=x&b=3","/record?a=y&b=1","/record?a=y&b=2","/record?a=y&b=3");
            };
            try(var it=new AttackRunner().iterator(c)) {while(it.hasNext())client.send(HttpRequest.newBuilder(f.uri(it.next().request())).build(),HttpResponse.BodyHandlers.discarding());}
            assertEquals(expected,f.received.stream().map(LocalFixture.Received::path).toList());
        }
    }
}
