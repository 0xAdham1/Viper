package com.viper.engine;
import com.viper.engine.payload.*;
import java.lang.management.ManagementFactory;
import java.util.*;
import javax.swing.*;
import java.util.concurrent.*;
/** Separate reproducible probe, not a benchmark of Burp transport or rendering. */
public final class PerformanceProbe {
    static long heap(){return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();}
    public static void main(String[] args)throws Exception {
        System.out.println("Java "+System.getProperty("java.version")+", "+System.getProperty("os.name")+" "+System.getProperty("os.arch")+", CPUs "+Runtime.getRuntime().availableProcessors()+", max heap "+Runtime.getRuntime().maxMemory());
        PayloadSet set=new PayloadSet("brute",new BruteForcerGenerator("0123456789",8,8),List.of(),"");
        AttackConfig c=new AttackConfig("a b",List.of(new PayloadPosition(0,1),new PayloadPosition(2,3)),List.of(set,set),AttackMode.CLUSTER_BOMB);
        long before=heap(),started=System.nanoTime();
        try(var it=new AttackRunner().iterator(c)) {
            it.next();System.out.println("First of 10^16 combinations: "+(System.nanoTime()-started)/1e6+" ms");
            for(int i=1;i<100_000;i++)it.next();
        }
        System.gc();System.out.println("100000 streamed requests: "+(System.nanoTime()-started)/1e6+" ms; heap before "+before+", after GC "+heap());
        List<AttackResult> retained=new ArrayList<>();
        for(int i=0;i<100_000;i++)retained.add(new AttackResult(i,List.of("payload"),200,100,1,false,List.of(),null));
        System.gc();System.out.println("100000 metadata rows retained: heap "+heap()+"; rows "+retained.size()+" (no response bodies)");
        SwingUtilities.invokeAndWait(()->{});
        long worst=0;
        for(int i=0;i<100;i++){long t=System.nanoTime();SwingUtilities.invokeAndWait(()->{});worst=Math.max(worst,System.nanoTime()-t);}
        System.out.println("Idle Swing EDT worst of 100 round trips: "+worst/1e6+" ms; native Burp UI not measured");
    }
}
