package com.viper.engine;
import burp.api.montoya.http.message.requests.HttpRequest;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LifecycleTest {
    static AttackConfig config(int count) {
        return new AttackConfig("a",List.of(new PayloadPosition(0,1)),List.of(new PayloadSet("x",java.util.stream.IntStream.range(0,count).mapToObj(Integer::toString).toList())),AttackMode.SNIPER);
    }
    static final class Results implements AttackExecutor.Listener {
        final BlockingQueue<AttackResult> rows=new LinkedBlockingQueue<>(); final CountDownLatch done=new CountDownLatch(1);
        public void onResult(AttackResult r){rows.add(r);}public void onProgress(int c,int t){}public void onComplete(boolean c){done.countDown();}
    }
    static void await(CountDownLatch latch) {try {assertTrue(latch.await(5,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}}
    @Test void pauseFinishesInflightAndResumeReleasesNextDispatch() {
        CountDownLatch first=new CountDownLatch(1),release=new CountDownLatch(1); AtomicInteger sent=new AtomicInteger();
        AttackExecutor e=new AttackExecutor(r->{if(sent.incrementAndGet()==1){first.countDown();await(release);}return null;},(s,r)->mock(HttpRequest.class));
        Results results=new Results();e.start(config(3),null,1,results);await(first);e.pause();release.countDown();
        try {assertNotNull(results.rows.poll(5,TimeUnit.SECONDS));}catch(InterruptedException ex){throw new AssertionError(ex);}
        assertEquals(1,sent.get());assertTrue(e.isRunning());e.resume();await(results.done);assertEquals(3,sent.get());
    }
    @Test void newRunDoesNotResetOldRunCancellationOrReceiveOldRows() {
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);AtomicInteger sends=new AtomicInteger();
        AttackExecutor e=new AttackExecutor(r->{if(sends.incrementAndGet()==1){entered.countDown();await(release);}return null;},(s,r)->mock(HttpRequest.class));
        Results old=new Results(),fresh=new Results();e.start(config(3),null,1,old);await(entered);
        e.start(config(1),null,1,fresh);await(fresh.done);assertEquals(1,fresh.rows.size());release.countDown();await(old.done);
        assertEquals(1,old.rows.stream().filter(r->r.attempts()>0).count());assertEquals(2,sends.get());assertFalse(e.isRunning());e.shutdown();
    }
    @Test void rateIsSharedAcrossWorkersAndIncludesRetries() {
        List<Long> timestamps=new CopyOnWriteArrayList<>();
        AttackExecutor e=new AttackExecutor(r->{timestamps.add(System.nanoTime());return null;},(s,r)->mock(HttpRequest.class));
        e.setRequestsPerSecond(20);e.setMaxRetries(1);Results results=new Results();e.start(config(5),null,5,results);await(results.done);
        assertEquals(10,timestamps.size());long elapsed=Collections.max(timestamps)-Collections.min(timestamps);
        assertTrue(elapsed>=400_000_000L,"10 attempts at 20/s must span approximately 450ms, got "+elapsed);e.shutdown();
    }
    @Test void transportInterruptDoesNotAbandonPendingWork() {
        AtomicInteger sent=new AtomicInteger();
        AttackExecutor executor=new AttackExecutor(r->{sent.incrementAndGet();Thread.currentThread().interrupt();return null;},(service,raw)->mock(HttpRequest.class));
        Results results=new Results();executor.start(config(1000),null,1,results);await(results.done);
        assertEquals(1,sent.get());assertFalse(executor.isRunning());
        assertEquals(1,results.rows.stream().filter(r->r.attempts()>0).count());
    }

}
