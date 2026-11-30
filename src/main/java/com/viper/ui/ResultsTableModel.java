package com.viper.ui;

import com.viper.engine.AttackResult;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/**
 * Backing model for the results table. Results are kept as discrete
 * {@link AttackResult} records in an ordered list, so a future
 * clustering/grouping layer can read and group them without reshaping this.
 *
 * <p>The fixed columns (#, Payload(s), Status, Error, Length, Time) are followed
 * by one dynamic boolean column per configured Grep-Match needle, so an
 * anomalous response is spotted at a glance. The grep labels are fixed at
 * construction (they come from the attack config and never change mid-attack).
 *
 * <p>All mutation must happen on the EDT (the attack executor's callbacks are
 * marshalled there by the UI).
 */
final class ResultsTableModel extends AbstractTableModel {

    private static final String[] FIXED_COLUMNS = {"#", "Payload(s)", "Status", "Error", "Length", "Time (ms)", "Outcome", "Attempts", "Details"};
    private static final int GREP_COLUMN_START = FIXED_COLUMNS.length;

    private final List<String> grepLabels;
    private final List<AttackResult> results = new ArrayList<>();

    ResultsTableModel() {
        this(List.of());
    }

    ResultsTableModel(List<String> grepLabels) {
        this.grepLabels = List.copyOf(grepLabels);
    }

    /** Append a result and notify the table (EDT only). */
    void addResult(AttackResult result) {
        int row = results.size();
        results.add(result);
        fireTableRowsInserted(row, row);
    }

    void addResults(List<AttackResult> batch) {
        if (batch.isEmpty()) return;
        int first=results.size(); results.addAll(batch);
        fireTableRowsInserted(first,results.size()-1);
    }
    List<AttackResult> snapshot() { return List.copyOf(results); }

    /** Clear all results (EDT only). */
    void clear() {
        int size = results.size();
        if (size > 0) {
            results.clear();
            fireTableRowsDeleted(0, size - 1);
        }
    }

    AttackResult getResultAt(int rowIndex) {
        return results.get(rowIndex);
    }

    @Override
    public int getRowCount() {
        return results.size();
    }

    @Override
    public int getColumnCount() {
        return FIXED_COLUMNS.length + grepLabels.size();
    }

    @Override
    public String getColumnName(int column) {
        if (column < GREP_COLUMN_START) {
            return FIXED_COLUMNS[column];
        }
        return grepLabels.get(column - GREP_COLUMN_START);
    }

    @Override
    public Class<?> getColumnClass(int columnIndex) {
        if (columnIndex >= GREP_COLUMN_START) {
            return Boolean.class;  // rendered as a checkbox, sorts matches together
        }
        return switch (columnIndex) {
            case 2, 4, 7 -> Integer.class;  // #, Status, Length
            case 3 -> Boolean.class;        // Error
            case 0, 5 -> Long.class;           // Time
            default -> String.class;        // Payload(s)
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        AttackResult r = results.get(rowIndex);
        if (columnIndex >= GREP_COLUMN_START) {
            int grep = columnIndex - GREP_COLUMN_START;
            return grep < r.grepMatches().size() && r.grepMatches().get(grep);
        }
        return switch (columnIndex) {
            case 0 -> r.index();
            case 1 -> r.payloadLabel();
            case 2 -> r.statusCode();
            case 3 -> r.error();
            case 4 -> r.responseLength();
            case 5 -> r.timeMillis();
            case 6 -> r.outcome().toString();
            case 7 -> r.attempts();
            case 8 -> r.errorMessage();
            default -> "";
        };
    }
}
