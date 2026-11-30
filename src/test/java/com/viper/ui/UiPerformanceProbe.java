package com.viper.ui;
import com.viper.engine.*;
import com.viper.engine.payload.*;
import javax.swing.*;
import javax.swing.table.TableRowSorter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public final class UiPerformanceProbe {
    public static void main(String[] args)throws Exception {
        AtomicLong worstBatch=new AtomicLong();CountDownLatch finished=new CountDownLatch(1);AtomicInteger beats=new AtomicInteger();AtomicLong worstGap=new AtomicLong();
        SwingUtilities.invokeAndWait(()->{
            ResultsTableModel model=new ResultsTableModel(); JTable table=new JTable(model);TableRowSorter<ResultsTableModel> sorter=new TableRowSorter<>(model);table.setRowSorter(sorter);
            sorter.setSortKeys(List.of(new RowSorter.SortKey(2,SortOrder.ASCENDING)));
            sorter.setRowFilter(RowFilter.regexFilter("200",2));
            long[] last={System.nanoTime()};
            javax.swing.Timer heartbeat=new javax.swing.Timer(10,e->{long now=System.nanoTime();worstGap.accumulateAndGet(now-last[0],Math::max);last[0]=now;beats.incrementAndGet();});heartbeat.start();
            javax.swing.Timer batches=new javax.swing.Timer(10,null);
            batches.addActionListener(e->{long t=System.nanoTime();List<AttackResult> rows=new ArrayList<>();
                for(int i=0;i<256;i++)rows.add(new AttackResult(model.getRowCount()+i,List.of("payload"),i%2==0?200:404,100,1,false,List.of(),null));
                model.addResults(rows);worstBatch.accumulateAndGet(System.nanoTime()-t,Math::max);
                if(model.getRowCount()>=10240){batches.stop();heartbeat.stop();finished.countDown();}
            });batches.start();
        });
        if(!finished.await(15,TimeUnit.SECONDS))throw new IllegalStateException("EDT workload did not finish");
        System.out.println("Headless JTable: 10240 metadata rows, batches of 256 every 10ms, status sort + 50% filter; heartbeat samples "+beats.get()+", worst gap "+worstGap.get()/1e6+" ms, worst batch "+worstBatch.get()/1e6+" ms. No painting/native editors/response bodies measured.");
    }
}
