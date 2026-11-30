package com.viper.engine;
import com.viper.engine.payload.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class SourceCleanupTest {
    @TempDir Path directory;
    @Test void runtimeFileReadsLastLineAndClosesCappedPreview() throws Exception {
        Path file=directory.resolve("payloads.txt");Files.writeString(file,"one\ntwo\nlast");
        var set=new PayloadSet("file",new RuntimeFileGenerator(file),List.of(),"");
        assertEquals(List.of("one","two","last"),set.resolve());assertEquals(List.of("one"),set.resolve(1));
        assertEquals(List.of("one","two","last"),set.resolve());
    }
    @Test void cappedPreviewClosesEverySource() {
        AtomicInteger opened=new AtomicInteger(),closed=new AtomicInteger();
        PayloadGenerator g=()->{opened.incrementAndGet();return new CloseableIterator<String>(){
            boolean shut;public boolean hasNext(){return !shut;}public String next(){return "x";}
            public void close(){if(!shut){shut=true;closed.incrementAndGet();}}
        };};
        PayloadSet set=new PayloadSet("x",g,List.of(),"");
        var c=new AttackConfig("ab",List.of(new PayloadPosition(0,1),new PayloadPosition(1,2)),List.of(set,set),AttackMode.CLUSTER_BOMB);
        assertEquals(3,new AttackRunner().generate(c,3).size());assertEquals(2,opened.get());assertEquals(opened.get(),closed.get());
    }
}
