package com.viper.engine;
import com.viper.engine.payload.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import burp.api.montoya.http.message.requests.HttpRequest;

class StreamingTest {
    @Test void enormousCartesianSpaceOnlyConsumesRequestedPrefix() {
        AtomicInteger reads=new AtomicInteger();
        PayloadGenerator g=new PayloadGenerator() {
            public Iterator<String> iterator() { return new Iterator<>() {
                long i; public boolean hasNext(){return i<1_000_000_000L;}
                public String next(){reads.incrementAndGet();return ""+i++;}
            }; }
            public long estimatedCount(){return 1_000_000_000L;}
        };
        PayloadSet set=new PayloadSet("x",g,List.of(),"");
        AttackConfig c=new AttackConfig("ab",List.of(new PayloadPosition(0,1),new PayloadPosition(1,2)),List.of(set,set),AttackMode.CLUSTER_BOMB);
        AttackRunner runner=new AttackRunner();
        assertEquals(1_000_000_000_000_000_000L,runner.count(c));
        assertEquals(10,runner.generate(c,10).size());
        assertTrue(reads.get()<20,"must not enumerate entire payload sets");
    }
    @Test void unknownProcessedCountAndOverflowAreHonest() {
        PayloadSet huge=new PayloadSet("x",new BruteForcerGenerator("abcd",1,60),List.of(),"");
        AttackConfig c=new AttackConfig("a",List.of(new PayloadPosition(0,1)),List.of(huge),AttackMode.SNIPER);
        assertEquals(-1,new AttackRunner().count(c));
        assertEquals(-1,new PayloadSet("s",new SimpleListGenerator(List.of("a")),List.of(x -> null),"").count());
    }
    @Test void blockedTransportBoundsProductionAndStopAllowsInflightCompletion() throws Exception {
        AtomicInteger generated=new AtomicInteger(); CountDownLatch full=new CountDownLatch(1),entered=new CountDownLatch(1),release=new CountDownLatch(1),done=new CountDownLatch(1);
        PayloadGenerator g=() -> new Iterator<>() {
            public boolean hasNext(){return true;}
            public String next(){int n=generated.incrementAndGet(); if(n==AttackExecutor.QUEUE_CAPACITY+2)full.countDown(); return ""+n;}
        };
        AttackConfig c=new AttackConfig("a",List.of(new PayloadPosition(0,1)),List.of(new PayloadSet("x",g,List.of(),"")),AttackMode.SNIPER);
        AttackExecutor e=new AttackExecutor(req -> {entered.countDown();try { release.await(); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }return null;},(svc,str)->mock(HttpRequest.class));
        List<AttackResult> results=new CopyOnWriteArrayList<>();
        e.start(c,null,1,new AttackExecutor.Listener(){
            public void onResult(AttackResult r){results.add(r);}
            public void onProgress(int c,int t){}
            public void onComplete(boolean c){done.countDown();}
        });
        assertTrue(entered.await(5,TimeUnit.SECONDS)); assertTrue(full.await(5,TimeUnit.SECONDS));
        assertEquals(AttackExecutor.QUEUE_CAPACITY,e.queuedCount());
        assertEquals(AttackExecutor.QUEUE_CAPACITY+2,generated.get());
        e.stop(); release.countDown(); assertTrue(done.await(5,TimeUnit.SECONDS));
        assertEquals(generated.get(),results.size());
        assertEquals(1,results.stream().filter(r->r.attempts()>0).count());
    }
}
