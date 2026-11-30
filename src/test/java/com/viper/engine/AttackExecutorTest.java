package com.viper.engine;

import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests the executor's generate→dispatch→results wiring with a mocked
 * {@link RequestSender}. No real network is touched: the Burp {@code HttpRequest}
 * static factory is bypassed via an injected request factory, and the
 * request/response objects are Mockito stubs.
 */
class AttackExecutorTest {

    // Sniper over one position with three payloads => three requests.
    private static AttackConfig config() {
        return new AttackConfig(
                "GET /?a=VAL1 HTTP/1.1",
                List.of(new PayloadPosition(8, 12)),
                List.of(new PayloadSet("nums", List.of("p1", "p2", "p3"))),
                AttackMode.SNIPER);
    }

    private static HttpRequestResponse stubResponse(int status, int length) {
        HttpRequestResponse rr = mock(HttpRequestResponse.class);
        HttpResponse resp = mock(HttpResponse.class);
        ByteArray bytes = mock(ByteArray.class);
        when(rr.copyToTempFile()).thenReturn(rr);
        when(rr.hasResponse()).thenReturn(true);
        when(rr.response()).thenReturn(resp);
        when(resp.statusCode()).thenReturn((short) status);
        when(resp.body()).thenReturn(bytes);
        when(bytes.length()).thenReturn(length);
        return rr;
    }

    /** Collecting listener with a latch that fires on completion. */
    private static final class CollectingListener implements AttackExecutor.Listener {
        final List<AttackResult> results = new CopyOnWriteArrayList<>();
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean cancelled = new AtomicBoolean();
        final AtomicInteger lastCompleted = new AtomicInteger();

        @Override
        public void onResult(AttackResult result) {
            results.add(result);
        }

        @Override
        public void onProgress(int completed, int total) {
            lastCompleted.set(completed);
        }

        @Override
        public void onComplete(boolean wasCancelled) {
            cancelled.set(wasCancelled);
            done.countDown();
        }
    }

    @Test
    void dispatchesEveryGeneratedRequestAndCollectsResults() throws InterruptedException {
        RequestSender sender = mock(RequestSender.class);
        HttpRequestResponse stub = stubResponse(200, 42);  // build before stubbing sender (avoid nested when())
        when(sender.send(any())).thenReturn(stub);

        HttpRequest stubRequest = mock(HttpRequest.class);
        AttackExecutor executor = new AttackExecutor(sender, (svc, str) -> stubRequest);

        CollectingListener listener = new CollectingListener();
        executor.start(config(), mock(HttpService.class), 5, listener);

        assertTrue(listener.done.await(10, TimeUnit.SECONDS), "attack did not complete");
        assertFalse(listener.cancelled.get());
        assertEquals(3, listener.results.size(), "one result per generated request");
        assertEquals(3, listener.lastCompleted.get());

        // Each result carries its payload, status, and length.
        List<String> payloads = listener.results.stream().map(AttackResult::payloadLabel).sorted().toList();
        assertEquals(List.of("p1", "p2", "p3"), payloads);
        assertTrue(listener.results.stream().allMatch(r -> r.statusCode() == 200));
        assertTrue(listener.results.stream().allMatch(r -> r.responseLength() == 42));

        org.mockito.Mockito.verify(sender, org.mockito.Mockito.times(3)).send(any());
    }

    @Test
    void failedSendsAreRecordedAsErrorRowsAfterRetries() throws InterruptedException {
        RequestSender sender = mock(RequestSender.class);
        when(sender.send(any())).thenReturn(null);  // never produces a response

        HttpRequest stubRequest = mock(HttpRequest.class);
        AttackExecutor executor = new AttackExecutor(sender, (svc, str) -> stubRequest);
        executor.setMaxRetries(2);  // 1 send + 2 retries = 3 attempts per request

        CollectingListener listener = new CollectingListener();
        executor.start(config(), mock(HttpService.class), 3, listener);

        assertTrue(listener.done.await(10, TimeUnit.SECONDS), "attack did not complete");
        assertEquals(3, listener.results.size());
        assertTrue(listener.results.stream().allMatch(AttackResult::error), "all rows should be errors");
        assertTrue(listener.results.stream().allMatch(r -> r.statusCode() == 0));
        // 3 requests x (1 + 2 retries) = 9 send attempts.
        org.mockito.Mockito.verify(sender, org.mockito.Mockito.times(9)).send(any());
    }

    @Test
    void grepMatcherProducesOneFlagPerNeedleOnEveryResult() throws InterruptedException {
        RequestSender sender = mock(RequestSender.class);
        HttpRequestResponse stub = stubResponse(200, 42);
        when(sender.send(any())).thenReturn(stub);

        HttpRequest stubRequest = mock(HttpRequest.class);
        AttackExecutor executor = new AttackExecutor(sender, (svc, str) -> stubRequest);
        executor.setGrepMatcher(new GrepMatcher(List.of("admin", "error"), false));

        CollectingListener listener = new CollectingListener();
        executor.start(config(), mock(HttpService.class), 2, listener);

        assertTrue(listener.done.await(10, TimeUnit.SECONDS), "attack did not complete");
        assertEquals(3, listener.results.size());
        assertTrue(listener.results.stream().allMatch(r -> r.grepMatches().size() == 2),
                "each result carries one flag per needle");
        assertTrue(listener.results.stream().noneMatch(AttackResult::error));
    }

    @Test
    void stopRetainsInflightResultAndCancelsPending() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        HttpRequestResponse rr = stubResponse(200,42);
        AtomicInteger sends = new AtomicInteger();
        AttackExecutor executor = new AttackExecutor(request -> {
            sends.incrementAndGet(); entered.countDown(); try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } return rr;
        }, (svc,str) -> mock(HttpRequest.class));
        CollectingListener listener = new CollectingListener();
        executor.start(config(), mock(HttpService.class),1,listener);
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        executor.stop();
        assertTrue(executor.isRunning(), "in-flight request still exists");
        release.countDown();
        assertTrue(listener.done.await(5,TimeUnit.SECONDS));
        assertEquals(1,sends.get());
        assertEquals(1,listener.results.stream().filter(r -> r.outcome()==AttackResult.Outcome.COMPLETED).count());
        assertTrue(listener.cancelled.get());
    }

    @Test
    void missingHttpResponseRetriesAndRetainsAttemptedRequest() throws Exception {
        AtomicInteger sends = new AtomicInteger();
        HttpRequestResponse empty = mock(HttpRequestResponse.class);
        AttackExecutor executor = new AttackExecutor(request -> { sends.incrementAndGet(); return empty; },
                (svc,str) -> mock(HttpRequest.class));
        executor.setMaxRetries(2);
        CollectingListener listener = new CollectingListener();
        executor.start(config(),mock(HttpService.class),2,listener);
        assertTrue(listener.done.await(5,TimeUnit.SECONDS));
        assertEquals(9,sends.get());
        assertTrue(listener.results.stream().allMatch(r -> r.attempts()==3 && r.outcome()==AttackResult.Outcome.UNCERTAIN && !r.attemptedRequest().isEmpty()));
    }

    @Test
    void constructionErrorsProduceRows() throws Exception {
        AttackExecutor executor = new AttackExecutor(request -> { throw new AssertionError(); },
                (svc,str) -> { throw new IllegalArgumentException("bad request"); });
        CollectingListener listener = new CollectingListener();
        executor.start(config(),mock(HttpService.class),2,listener);
        assertTrue(listener.done.await(5,TimeUnit.SECONDS));
        assertEquals(3,listener.results.size());
        assertTrue(listener.results.stream().allMatch(r -> r.attempts()==0 && r.outcome()==AttackResult.Outcome.FAILED && r.errorMessage().contains("bad request")));
    }
    @Test
    void responseProcessingFailureStillProducesEveryRow() throws Exception {
        HttpRequestResponse broken=stubResponse(200,42);
        when(broken.copyToTempFile()).thenThrow(new IllegalStateException("storage failure"));
        AttackExecutor executor=new AttackExecutor(request -> broken,(svc,str) -> mock(HttpRequest.class));
        CollectingListener listener=new CollectingListener();executor.start(config(),null,2,listener);
        assertTrue(listener.done.await(5,TimeUnit.SECONDS));assertEquals(3,listener.results.size());
        assertTrue(listener.results.stream().allMatch(r -> r.outcome()==AttackResult.Outcome.UNCERTAIN && r.errorMessage().contains("storage failure") && r.request()!=null));
    }

}
