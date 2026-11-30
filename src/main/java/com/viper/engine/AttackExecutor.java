package com.viper.engine;

import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

/** Per-run producer, bounded queue and workers. Stop never assumes network cancellation. */
public final class AttackExecutor {
    public static final int QUEUE_CAPACITY = 64;
    public interface Listener {
        void onResult(AttackResult result);
        void onProgress(int completed, int total);
        default void onProgress(long completed, long total) {
            onProgress((int)Math.min(Integer.MAX_VALUE,completed), total > Integer.MAX_VALUE ? -1 : (int)total);
        }
        void onComplete(boolean cancelled);
    }
    private final RequestSender sender;
    private final BiFunction<HttpService,String,HttpRequest> requestFactory;
    private volatile boolean updateContentLength = true;
    private volatile GrepMatcher grepMatcher = new GrepMatcher(List.of(),false);
    private volatile int maxRetries;
    private volatile double requestsPerSecond;
    private volatile Run current;
    private final Set<Run> runs = ConcurrentHashMap.newKeySet();
    public AttackExecutor(RequestSender sender) { this(sender,(service,raw) -> HttpRequest.httpRequest(service,burp.api.montoya.core.ByteArray.byteArray(RequestBytes.encode(raw)))); }
    AttackExecutor(RequestSender sender, BiFunction<HttpService,String,HttpRequest> factory) {
        this.sender=sender; requestFactory=factory;
    }
    public void setUpdateContentLength(boolean value) { updateContentLength=value; }
    public void setGrepMatcher(GrepMatcher value) { grepMatcher=value == null ? new GrepMatcher(List.of(),false) : value; }
    /** Explicit opt-in: missing responses may already have caused server-side effects. */
    public void setMaxRetries(int value) { maxRetries=Math.max(0,value); }
    public void setRequestsPerSecond(double value) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Rate must be finite and non-negative");
        requestsPerSecond=value;
    }
    public boolean isRunning() { Run r=current; return r != null && !r.finished; }
    public int queuedCount() { Run r=current; return r == null ? 0 : r.queue.size(); }
    public long attemptsSent() { Run r=current; return r == null ? 0 : r.sent.get(); }
    public void pause() { Run r=current; if(r != null) synchronized(r.gate) { r.paused=true; } }
    public void resume() { Run r=current; if(r != null) synchronized(r.gate) { r.paused=false; r.gate.notifyAll(); } }
    public void stop() { Run r=current; if(r != null) r.stop(); }
    public void shutdown() { runs.forEach(Run::stop); }
    public synchronized void start(AttackConfig c,HttpService service,int threads,Listener listener) {
        stop();
        Run r=new Run(c,service,Math.max(1,threads),listener);
        current=r; runs.add(r); r.manager.start();
    }
    private static Thread daemon(String name,Runnable action) {
        Thread t=new Thread(action,name); t.setDaemon(true); return t;
    }
    private record Work(long index,GeneratedRequest generated) {}
    private final class Run {
        final AttackConfig config; final HttpService service; final Listener listener; final int workers;
        final boolean fixLength=updateContentLength; final GrepMatcher grep=grepMatcher;
        final int retries=maxRetries; final double rate=requestsPerSecond;
        final ArrayBlockingQueue<Work> queue=new ArrayBlockingQueue<>(QUEUE_CAPACITY);
        final Object gate=new Object(); final AtomicLong sent=new AtomicLong();
        final Thread manager; final CountDownLatch workersDone;
        volatile boolean cancelled, produced, finished; boolean paused;
        long nextSend, completed, total=-1;
        Run(AttackConfig c,HttpService s,int w,Listener l) {
            config=c; service=s; workers=w; listener=l; workersDone=new CountDownLatch(w);
            manager=daemon("viper-prepare",this::produce);
        }
        void stop() {
            synchronized(gate) { cancelled=true; paused=false; gate.notifyAll(); }
            manager.interrupt(); // producer only; workers may be inside Burp transport
        }
        boolean permit() throws InterruptedException {
            synchronized(gate) {
                for (;;) {
                    if(Thread.currentThread().isInterrupted()) throw new InterruptedException("Worker interrupted before dispatch");
                    if(cancelled) return false;
                    if(paused) { gate.wait(); continue; }
                    long remaining=nextSend-System.nanoTime();
                    if(rate>0 && remaining>0) { TimeUnit.NANOSECONDS.timedWait(gate,remaining); continue; }
                    nextSend=System.nanoTime()+(rate>0 ? (long)(1_000_000_000d/rate) : 0);
                    sent.incrementAndGet(); return true;
                }
            }
        }
        void produce() {
            for(int i=0;i<workers;i++) daemon("viper-worker",this::consume).start();
            long index=0;
            try (var it=new AttackRunner().iterator(config)) {
                total=new AttackRunner().count(config);
                progress();
                while(!cancelled && it.hasNext()) {
                    Work work=new Work(++index,it.next());
                    try { queue.put(work); }
                    catch(InterruptedException e) { recordCancelled(work); break; }
                }
            } catch(Exception e) {
                if(!cancelled) emit(new AttackResult(++index,List.of(),0,0,0,true,grep.match(""),null,
                        AttackResult.Outcome.FAILED,0,"Payload preparation: "+e,config.baseRequest(),null,""));
            } finally {
                produced=true;
                boolean interrupted=false;
                for (;;) {
                    try { workersDone.await(); break; }
                    catch(InterruptedException e) { interrupted=true; }
                }
                finished=true; runs.remove(this);
                listener.onComplete(cancelled);
                if(interrupted) Thread.currentThread().interrupt();
            }
        }
        void consume() {
            try {
                while(!produced || !queue.isEmpty()) {
                    try {
                        Work work=queue.poll(50,TimeUnit.MILLISECONDS);
                        if(work != null) execute(work);
                    } catch(InterruptedException e) {
                        // A transport can leave its worker interrupted. Stop production,
                        // then drain and account for queued work rather than abandoning it.
                        stop();
                    }
                }
            } finally { workersDone.countDown(); }
        }
        synchronized void progress() { listener.onProgress(completed,total); }
        synchronized void emit(AttackResult result) {
            listener.onResult(result); completed++; progress();
        }
        void recordCancelled(Work w) {
            emit(new AttackResult(w.index,w.generated.payloads(),0,0,0,false,grep.match(""),null,
                AttackResult.Outcome.CANCELLED_BEFORE_SEND,0,"Stopped before dispatch",w.generated.request(),null,""));
        }
        void execute(Work w) {
            if(cancelled) { recordCancelled(w); return; }
            String raw=w.generated.request(); HttpRequest request=null; HttpRequestResponse rr=null;
            int attempts=0,status=0,length=0; String message="",type="";
            var outcome=AttackResult.Outcome.FAILED;
            List<Boolean> matches=grep.match(""); long start=System.nanoTime();
            try {
                if(fixLength) raw=ContentLength.update(raw);
                request=requestFactory.apply(service,raw);
                if(request == null) throw new IllegalStateException("Request factory returned null");
                for(int i=0;i<=retries;i++) {
                    if(!permit()) { if(attempts==0) outcome=AttackResult.Outcome.CANCELLED_BEFORE_SEND; break; }
                    attempts++; outcome=AttackResult.Outcome.UNCERTAIN;
                    try {
                        rr=sender.send(request);
                        if(rr != null && rr.hasResponse() && rr.response()!=null) { outcome=AttackResult.Outcome.COMPLETED; break; }
                        message="No HTTP response; server processing is unknown";
                    } catch(Exception e) { message=e.toString(); if(e instanceof InterruptedException) { Thread.currentThread().interrupt(); break; } }
                }
                if(outcome==AttackResult.Outcome.COMPLETED) {
                    status=rr.response().statusCode(); length=rr.response().body().length();
                    type=Objects.toString(rr.response().headerValue("Content-Type"),"");
                    matches=grep.match(rr.response().toString());
                    HttpRequestResponse stored=rr.copyToTempFile();
                    if(stored != null) rr=stored;
                    message="";
                }
            } catch(Exception e) {
                message="Request construction or response processing: "+e;
                outcome=attempts==0 ? AttackResult.Outcome.FAILED : AttackResult.Outcome.UNCERTAIN;
            }
            emit(new AttackResult(w.index,w.generated.payloads(),status,length,(System.nanoTime()-start)/1_000_000,
                outcome==AttackResult.Outcome.FAILED || outcome==AttackResult.Outcome.UNCERTAIN,
                matches,rr,outcome,attempts,message,raw,request,type));
        }
    }
}
