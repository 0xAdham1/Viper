package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import burp.api.montoya.ui.editor.EditorOptions;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import com.viper.engine.AttackConfig;
import com.viper.engine.AttackExecutor;
import com.viper.engine.AttackMode;
import com.viper.engine.AttackResult;
import com.viper.engine.BurpRequestSender;
import com.viper.engine.GrepMatcher;

import javax.swing.*;
import com.viper.engine.HideRule;
import com.viper.engine.ResultCsv;
import java.util.ArrayList;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * A standalone attack window (like Burp Intruder's own attack window): the attack
 * configuration summary on the left, the live results table and a Request/Response
 * inspector on the right. Each Start-attack opens a new one.
 *
 * <p>The window owns its own {@link AttackExecutor}; closing it (or
 * {@link #dispose()}) cancels the attack and shuts the pool down. All HTTP runs on
 * the executor's threads; all table/counter updates are marshalled to the EDT.
 */
final class AttackWindow {

    private final MontoyaApi api;
    private final AttackConfig config;
    private final HttpService service;
    private final int threads;
    private final boolean updateContentLength;
    private final GrepMatcher grepMatcher;
    private final int maxRetries;

    private final AttackExecutor executor;
    private final ResultsTableModel model;
    private final JTable table;
    private final TableRowSorter<ResultsTableModel> sorter;
    private final JTextField filterField = new JTextField(18);
    private final HttpRequestEditor requestEditor;
    private final HttpResponseEditor responseEditor;
    private final JLabel counterLabel = new JLabel("0 / 0");
    private final JButton stopButton = new JButton("Stop");
    private final JButton exportButton = new JButton("Export CSV");
    private final JFrame frame;
    private final ArrayBlockingQueue<AttackResult> pending = new ArrayBlockingQueue<>(1024);
    private final List<HideRule> rules = new ArrayList<>();
    private final JPanel ruleBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
    private final JLabel visibility = new JLabel("No results yet");
    private final JButton pauseButton = new JButton("Pause");
    private final JCheckBox errorsOnly = new JCheckBox("Errors only");
    private final javax.swing.Timer timer = new javax.swing.Timer(100,e -> flush());
    private volatile boolean disposed, done, stopped;
    private volatile long completed, total=-1;
    private long started, errors;
    private boolean paused;
    private Runnable onClose = () -> {};
    void onClose(Runnable callback) { onClose=callback; }
    void setRate(double rate) { executor.setRequestsPerSecond(rate); }


    AttackWindow(MontoyaApi api, AttackConfig config, HttpService service, int threads,
                 boolean updateContentLength, GrepMatcher grepMatcher, int maxRetries) {
        this.api = api;
        this.config = config;
        this.service = service;
        this.threads = threads;
        this.updateContentLength = updateContentLength;
        this.grepMatcher = grepMatcher == null ? new GrepMatcher(List.of(), false) : grepMatcher;
        this.maxRetries = Math.max(0, maxRetries);
        this.executor = new AttackExecutor(new BurpRequestSender(api));
        this.executor.setUpdateContentLength(updateContentLength);
        this.executor.setGrepMatcher(this.grepMatcher);
        this.executor.setMaxRetries(this.maxRetries);
        this.model = new ResultsTableModel(this.grepMatcher.needles());
        this.table = new JTable(model);
        this.sorter = new TableRowSorter<>(model);
        this.requestEditor = api.userInterface().createHttpRequestEditor(EditorOptions.READ_ONLY);
        this.responseEditor = api.userInterface().createHttpResponseEditor(EditorOptions.READ_ONLY);
        this.frame = new JFrame("Viper attack of " + targetLabel());
        build();
    }

    /** Show the window and start the attack. */
    boolean isDisposed() { return disposed; }

    void open() {
        frame.setVisible(true);
        runAttack();
    }

    /** Cancel the attack, shut the pool down, and close the window. */
    void dispose() {
        disposed = true; timer.stop(); pending.clear(); executor.shutdown();
        frame.dispose();
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private void build() {
        JPanel content = new JPanel(new BorderLayout());
        JPanel top = new JPanel(new BorderLayout());
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pauseButton.addActionListener(e -> {
            paused=!paused; if(paused) executor.pause(); else executor.resume();
            pauseButton.setText(paused ? "Resume" : "Pause");
        });
        stopButton.addActionListener(e -> stopAttack());
        exportButton.setText("Export all"); exportButton.addActionListener(e -> exportCsv(false));
        JButton visibleExport=new JButton("Export visible"); visibleExport.addActionListener(e -> exportCsv(true));
        JButton details=new JButton("Run details");
        JComponent detailPanel=buildSidePanel(); detailPanel.setVisible(false);
        details.addActionListener(e -> {detailPanel.setVisible(!detailPanel.isVisible()); content.revalidate();});
        toolbar.add(pauseButton); toolbar.add(stopButton); toolbar.add(exportButton); toolbar.add(visibleExport); toolbar.add(details);
        top.add(toolbar,BorderLayout.NORTH); top.add(counterLabel,BorderLayout.CENTER); top.add(detailPanel,BorderLayout.SOUTH);
        content.add(top,BorderLayout.NORTH);
        content.add(buildResultsPanel(),BorderLayout.CENTER);
        frame.setContentPane(content);
        frame.setSize(1050, 620);
        frame.setLocationByPlatform(true);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                disposed=true; timer.stop(); pending.clear(); executor.shutdown(); onClose.run();
            }
        });

        // Keep the window in Burp's current theme.
        api.userInterface().applyThemeToComponent(content);
    }

    private JComponent buildSidePanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 10, 10, 6),
                BorderFactory.createTitledBorder("Attack configuration")));

        panel.add(field("Attack type", attackTypeLabel()));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Target", targetLabel()));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Payload positions", String.valueOf(config.positions().size())));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Payload sets", String.valueOf(config.payloadSets().size())));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Threads", String.valueOf(threads)));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Update Content-Length", updateContentLength ? "on" : "off"));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Retries", String.valueOf(maxRetries)));
        panel.add(Box.createVerticalStrut(6));
        panel.add(field("Grep matches", String.valueOf(grepMatcher.needles().size())));
        panel.add(Box.createVerticalStrut(14));

        return panel;
    }

    private JComponent buildResultsPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 6, 10, 10));

        JPanel filters=new JPanel(new BorderLayout());
        filters.add(buildFilterBar(),BorderLayout.NORTH); filters.add(ruleBar,BorderLayout.CENTER); filters.add(visibility,BorderLayout.SOUTH);
        panel.add(filters, BorderLayout.NORTH);

        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(false);
        table.setFillsViewportHeight(true);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelectedResult();
            }
        });
        installContextMenu();
        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setPreferredSize(new Dimension(740, 260));
        tableScroll.setMinimumSize(new Dimension(200, 120));

        JTabbedPane inspector = new JTabbedPane();
        inspector.addTab("Request", requestEditor.uiComponent());
        inspector.addTab("Response", responseEditor.uiComponent());
        inspector.setMinimumSize(new Dimension(200, 120));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        split.setResizeWeight(0.55);
        split.setBorder(null);
        split.setTopComponent(tableScroll);
        split.setBottomComponent(inspector);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    // A live filter over the results table: typing narrows rows to those whose
    // payload or status contains the text (case-insensitive). Lets you find the
    // one odd response in a huge attack without scrolling.
    private JComponent buildFilterBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        bar.add(new JLabel("Filter:"));
        filterField.setToolTipText("Show only rows whose payload or status contains this text.");
        filterField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        bar.add(filterField);
        JButton clear = new JButton("Clear");
        clear.setText("Reset all filters");
        clear.addActionListener(e -> {rules.clear(); errorsOnly.setSelected(false); filterField.setText(""); applyFilter(); refreshRules();});
        bar.add(clear);
        errorsOnly.addActionListener(e -> applyFilter()); bar.add(errorsOnly);
        return bar;
    }

    private void applyFilter() {
        String text = filterField.getText().trim().toLowerCase(java.util.Locale.ROOT);
        sorter.setRowFilter(new RowFilter<>() {
            public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                AttackResult r=model.getResultAt(entry.getIdentifier());
                return (!errorsOnly.isSelected() || r.error())
                    && (text.isEmpty() || r.payloadLabel().toLowerCase(java.util.Locale.ROOT).contains(text) || String.valueOf(r.statusCode()).contains(text))
                    && rules.stream().noneMatch(rule -> rule.matches(r));
            }
        });
        updateVisibility();
    }
    private void updateVisibility() {
        int all=model.getRowCount(), visible=table.getRowCount();
        visibility.setText(all==0 ? "No results yet" : visible==0 ? "All "+all+" results are hidden" : visible+" visible / "+(all-visible)+" hidden / "+all+" retained");
    }
    private void refreshRules() {
        ruleBar.removeAll();
        for(HideRule rule:rules) {
            JButton remove=new JButton(rule+" ×");
            remove.setToolTipText("Remove this hide rule");
            remove.addActionListener(e -> {rules.remove(rule);refreshRules();applyFilter();}); ruleBar.add(remove);
        }
        ruleBar.revalidate(); ruleBar.repaint();
    }
    private void previewRule(AttackResult r) {
        JTextField status=new JTextField(""+r.statusCode()), type=new JTextField(HideRule.normalize(r.contentType()));
        JTextField min=new JTextField(""+r.responseLength()), max=new JTextField(""+r.responseLength());
        JLabel count=new JLabel(); JPanel panel=new JPanel(new java.awt.GridLayout(0,2,6,6));
        panel.add(new JLabel("Status (exact)")); panel.add(status); panel.add(new JLabel("Content type (without parameters)")); panel.add(type);
        panel.add(new JLabel("Minimum body bytes (inclusive)")); panel.add(min); panel.add(new JLabel("Maximum body bytes (inclusive)")); panel.add(max);
        panel.add(count); panel.add(new JLabel("Metadata match only; different responses may match."));
        Runnable update=() -> {
            try { HideRule rule=new HideRule(Integer.parseInt(status.getText()),type.getText(),Integer.parseInt(min.getText()),Integer.parseInt(max.getText()));
                long matches=model.snapshot().stream().filter(rule::matches).count(); count.setText(matches+" existing rows match");
            } catch(IllegalArgumentException e) { count.setText("Invalid rule: "+e.getMessage()); }
        };
        DocumentListener change=new DocumentListener() {
            public void insertUpdate(DocumentEvent e){update.run();} public void removeUpdate(DocumentEvent e){update.run();} public void changedUpdate(DocumentEvent e){update.run();}
        };
        for(var field:List.of(status,type,min,max)) field.getDocument().addDocumentListener(change);
        update.run();
        if(JOptionPane.showConfirmDialog(frame,panel,"Hide responses like this",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        try { rules.add(new HideRule(Integer.parseInt(status.getText()),type.getText(),Integer.parseInt(min.getText()),Integer.parseInt(max.getText()))); refreshRules(); applyFilter(); }
        catch(IllegalArgumentException e){JOptionPane.showMessageDialog(frame,e.getMessage());}
    }

    // Right-click a result row: push it to Repeater or copy the URL / raw
    // request / raw response to the clipboard.
    private void installContextMenu() {
        table.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { maybeShow(e); }
            @Override public void mouseReleased(MouseEvent e) { maybeShow(e); }

            private void maybeShow(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                int viewRow = table.rowAtPoint(e.getPoint());
                if (viewRow < 0) {
                    return;
                }
                if (!table.getSelectionModel().isSelectedIndex(viewRow)) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                }
                selectedResult().ifPresent(result -> buildRowMenu(result).show(table, e.getX(), e.getY()));
            }
        });
    }

    private JPopupMenu buildRowMenu(AttackResult result) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem hide=new JMenuItem("Hide responses like this");
        hide.setEnabled(result.outcome()==AttackResult.Outcome.COMPLETED);
        hide.addActionListener(e -> previewRule(result)); menu.add(hide);

        JMenuItem toRepeater = new JMenuItem("Send to Repeater");
        toRepeater.setEnabled(result.request() != null);
        toRepeater.addActionListener(e -> {
            HttpRequest request = result.request();
            api.repeater().sendToRepeater(request, "Viper #" + result.index());
        });
        menu.add(toRepeater);

        menu.addSeparator();

        JMenuItem copyUrl = new JMenuItem("Copy URL");
        copyUrl.setEnabled(result.request() != null);
        copyUrl.addActionListener(e -> copyToClipboard(result.request().url()));
        menu.add(copyUrl);

        JMenuItem copyRequest = new JMenuItem("Copy request");
        copyRequest.setEnabled(result.request() != null);
        copyRequest.addActionListener(e -> copyToClipboard(result.request().toString()));
        menu.add(copyRequest);

        JMenuItem copyResponse = new JMenuItem("Copy response");
        boolean hasResponse = result.requestResponse() != null
                && result.requestResponse().hasResponse()
                && result.requestResponse().response() != null;
        copyResponse.setEnabled(hasResponse);
        copyResponse.addActionListener(e -> copyToClipboard(result.requestResponse().response().toString()));
        menu.add(copyResponse);

        return menu;
    }

    private static void copyToClipboard(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(text == null ? "" : text), null);
    }

    private JComponent field(String label, String value) {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        JLabel name = new JLabel(label + ":");
        name.setPreferredSize(new Dimension(120, name.getPreferredSize().height));
        row.add(name, BorderLayout.WEST);
        row.add(new JLabel(value), BorderLayout.CENTER);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    // ------------------------------------------------------------------
    // Attack lifecycle
    // ------------------------------------------------------------------

    private void runAttack() {
        model.clear(); started=System.nanoTime(); timer.start();
        executor.start(config,service,threads,new AttackExecutor.Listener() {
            public void onResult(AttackResult r) {
                boolean interrupted=false;
                try {
                    while(!disposed) {
                        try { if(pending.offer(r,100,TimeUnit.MILLISECONDS)) break; }
                        catch(InterruptedException e) { interrupted=true; }
                    }
                } finally { if(interrupted) Thread.currentThread().interrupt(); }
            }
            public void onProgress(int c,int t) { completed=c; total=t; }
            public void onProgress(long c,long t) { completed=c; total=t; }
            public void onComplete(boolean cancelled) { stopped=cancelled; done=true; }
        });
    }
    private void flush() {
        if(disposed)return;
        int selected=table.getSelectedRow(); int modelRow=selected<0 ? -1 : table.convertRowIndexToModel(selected);
        List<AttackResult> batch=new ArrayList<>(); pending.drainTo(batch,256);
        errors+=batch.stream().filter(AttackResult::error).count(); model.addResults(batch);
        if(modelRow>=0) { int view=table.convertRowIndexToView(modelRow); if(view>=0)table.setRowSelectionInterval(view,view); }
        double seconds=(System.nanoTime()-started)/1_000_000_000d;
        counterLabel.setText(completed+" / "+(total<0?"unknown":total)+" settled · "+String.format(java.util.Locale.ROOT,"%.1f",executor.attemptsSent()/Math.max(.001,seconds))+" requests/s average · "+errors+" errors"+(done?(stopped?" · stopped":" · done"):""));
        updateVisibility();
        if(done && pending.isEmpty()) {timer.stop();stopButton.setEnabled(false);pauseButton.setEnabled(false);}
    }

    private void stopAttack() {
        stopButton.setEnabled(false);
        pauseButton.setEnabled(false); executor.stop();
    }

    private java.util.Optional<AttackResult> selectedResult() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(model.getResultAt(table.convertRowIndexToModel(viewRow)));
    }

    private void showSelectedResult() {
        requestEditor.setRequest(HttpRequest.httpRequest());
        responseEditor.setResponse(HttpResponse.httpResponse());
        java.util.Optional<AttackResult> selected = selectedResult();
        if (selected.isEmpty()) {
            return;
        }
        AttackResult result = selected.get();
        if(result.request()!=null) requestEditor.setRequest(result.request());
        else if(!result.attemptedRequest().isEmpty()) {
            try { requestEditor.setRequest(HttpRequest.httpRequest(service,result.attemptedRequest())); }
            catch(RuntimeException invalid) { api.logging().logToError("Cannot render attempted request: "+invalid.getMessage()); }
        }
        if (result.requestResponse() == null) return;
        HttpRequest request = result.request();
        if (request != null) {
            requestEditor.setRequest(request);
        }
        if (result.requestResponse().hasResponse() && result.requestResponse().response() != null) {
            responseEditor.setResponse(result.requestResponse().response());
        } else {
            responseEditor.setResponse(HttpResponse.httpResponse());
        }
    }

    // ------------------------------------------------------------------
    // CSV export
    // ------------------------------------------------------------------

    // Export every result row (model order, not the filtered view) to CSV so an
    // attack's findings can be triaged, diffed, or archived outside Burp.
    private void exportCsv(boolean visibleOnly) {
        JFileChooser chooser=new JFileChooser(); chooser.setSelectedFile(new java.io.File("viper-results.csv"));
        if(chooser.showSaveDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
        Path path=chooser.getSelectedFile().toPath();
        List<AttackResult> waiting=new ArrayList<>(); pending.drainTo(waiting);
        errors+=waiting.stream().filter(AttackResult::error).count(); model.addResults(waiting);
        List<AttackResult> rows=new ArrayList<>();
        if(visibleOnly) for(int i=0;i<table.getRowCount();i++) rows.add(model.getResultAt(table.convertRowIndexToModel(i)));
        else rows.addAll(model.snapshot());
        new SwingWorker<Void,Void>() {
            protected Void doInBackground() throws Exception {
                try(var writer=Files.newBufferedWriter(path,StandardCharsets.UTF_8)){ResultCsv.write(writer,rows);} return null;
            }
            protected void done() {
                try {get();JOptionPane.showMessageDialog(frame,"Exported "+rows.size()+" results to "+path);}
                catch(Exception e){JOptionPane.showMessageDialog(frame,"Export failed: "+e.getMessage());}
            }
        }.execute();
    }

    // ------------------------------------------------------------------
    // Labels
    // ------------------------------------------------------------------

    private String attackTypeLabel() {
        AttackMode mode = config.mode();
        return switch (mode) {
            case SNIPER -> "Sniper";
            case BATTERING_RAM -> "Battering ram";
            case PITCHFORK -> "Pitchfork";
            case CLUSTER_BOMB -> "Cluster bomb";
        };
    }

    private String targetLabel() {
        if (service == null) {
            return "target";
        }
        return (service.secure() ? "https" : "http") + "://" + service.host() + ":" + service.port();
    }
}
