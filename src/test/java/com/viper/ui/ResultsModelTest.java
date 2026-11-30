package com.viper.ui;
import com.viper.engine.*;
import org.junit.jupiter.api.Test;
import javax.swing.*;
import javax.swing.table.TableRowSorter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
class ResultsModelTest {
    @Test void batchedEventsKeepSelectionAndFiltersRetainData() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            ResultsTableModel model=new ResultsTableModel();AtomicInteger events=new AtomicInteger();model.addTableModelListener(e->events.incrementAndGet());
            JTable table=new JTable(model);TableRowSorter<ResultsTableModel> sorter=new TableRowSorter<>(model);table.setRowSorter(sorter);
            AttackResult r=new AttackResult(1,List.of("a"),200,10,0,false,List.of(),null);
            model.addResults(Collections.nCopies(100,r));assertEquals(1,events.get());table.setRowSelectionInterval(50,50);
            model.addResults(Collections.nCopies(100,r));assertEquals(50,table.getSelectedRow());assertEquals(2,events.get());
            sorter.setRowFilter(RowFilter.regexFilter("404",2));assertEquals(0,table.getRowCount());assertEquals(200,model.snapshot().size());
            sorter.setRowFilter(null);assertEquals(200,table.getRowCount());
        });
    }
}
