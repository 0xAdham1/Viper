package com.viper.fixture;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Loopback-only deterministic test server, also runnable for manual Burp checks. */
public final class LocalFixture implements AutoCloseable {
    public record Received(String method, String path, Map<String,List<String>> headers, byte[] body) {}
    public final BlockingQueue<Received> received=new LinkedBlockingQueue<>();
    public final CountDownLatch delayEntered=new CountDownLatch(1), releaseDelay=new CountDownLatch(1);
    private final HttpServer server;
    private final ExecutorService workers=Executors.newCachedThreadPool();
    public LocalFixture(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.setExecutor(workers);server.createContext("/",this::handle);server.start();
    }
    public int port(){return server.getAddress().getPort();}
    public URI uri(String path) {
        InetAddress address = server.getAddress().getAddress();
        String host = address.getHostAddress();
        if (address instanceof Inet6Address) {
            host = "[" + host + "]";
        }
        return URI.create("http://" + host + ":" + port() + path);
    }
    private void handle(HttpExchange x) throws IOException {
        byte[] request=x.getRequestBody().readAllBytes();
        Received record=new Received(x.getRequestMethod(),x.getRequestURI().toString(),Map.copyOf(x.getRequestHeaders()),request); received.add(record);
        Map<String,String> params=new HashMap<>();
        String query=x.getRequestURI().getRawQuery();
        if(query!=null)for(String part:query.split("&")){String[] pair=part.split("=",2);params.put(pair[0],pair.length==2?URLDecoder.decode(pair[1],StandardCharsets.UTF_8):"");}
        int status=200;byte[] body;String type="text/plain; charset=utf-8";
        try {
            switch(x.getRequestURI().getPath()) {
                case "/disconnect" -> {x.close();return;}
                case "/delay" -> {delayEntered.countDown();if(params.containsKey("ms"))new CountDownLatch(1).await(Long.parseLong(params.get("ms")),TimeUnit.MILLISECONDS);else releaseDelay.await();body="released".getBytes(StandardCharsets.UTF_8);}
                case "/429" -> {status=429;x.getResponseHeaders().set("Retry-After","2");body="rate limited".getBytes(StandardCharsets.UTF_8);}
                case "/unicode" -> body="مرحبا — 日本語 🐍".getBytes(StandardCharsets.UTF_8);
                case "/binary" -> {type="application/octet-stream";body=new byte[256];for(int i=0;i<256;i++)body[i]=(byte)i;}
                case "/large" -> {type="application/octet-stream";body=new byte[2*1024*1024];Arrays.fill(body,(byte)'L');}
                case "/redirect" -> {status=302;x.getResponseHeaders().set("Location","/unicode");body=new byte[0];}
                case "/status" -> {status=Integer.parseInt(params.getOrDefault("code","200"));body=new byte[Integer.parseInt(params.getOrDefault("size","16"))];Arrays.fill(body,(byte)'X');type=params.getOrDefault("type","text/plain");}
                case "/records" -> {body=received.stream().map(r->r.method()+" "+r.path()+" "+Base64.getEncoder().encodeToString(r.body())).reduce("",(a,b)->a+b+"\n").getBytes(StandardCharsets.UTF_8);}
                default -> {ByteArrayOutputStream out=new ByteArrayOutputStream();out.write((record.method()+" "+record.path()+"\n"+record.headers()+"\n").getBytes(StandardCharsets.UTF_8));out.write(request);body=out.toByteArray();}
            }
            x.getResponseHeaders().set("Content-Type",type);x.sendResponseHeaders(status,body.length==0?-1:body.length);
            x.getResponseBody().write(body);
        } catch(InterruptedException e) {Thread.currentThread().interrupt();}
        finally {x.close();}
    }
    public void close(){releaseDelay.countDown();server.stop(0);workers.shutdownNow();}
    public static void main(String[] args)throws Exception {
        LocalFixture fixture=new LocalFixture(args.length==0?0:Integer.parseInt(args[0]));
        Runtime.getRuntime().addShutdownHook(new Thread(fixture::close));
        System.out.println("Viper local fixture: "+fixture.uri("/")); new CountDownLatch(1).await();
    }
}
