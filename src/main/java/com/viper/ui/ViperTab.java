package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.Range;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.ui.Selection;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import com.viper.engine.AttackConfig;
import com.viper.engine.AttackRunner;
import com.viper.engine.AttackMode;
import com.viper.engine.GrepMatcher;
import com.viper.engine.PayloadMarkers;
import com.viper.engine.PayloadSet;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JToggleButton;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The main "Viper" suite-tab: the attack <em>configuration</em> view, laid out like
 * Burp Intruder — an attack-type bar with a prominent Start button, a target row, a
 * positions toolbar over an editable request editor (positions shown inline as
 * {@code §…§} markers), and a "Payloads" panel on the right.
 *
 * <p>Clicking Start opens a separate {@link AttackWindow} that runs the attack and
 * shows the live results table + inspector, mirroring Burp's own attack windows.
 */
public final class ViperTab {

    private static final Color START_GREEN = new Color(0x2E, 0x7D, 0x32);

    private final MontoyaApi api;
    private final List<AttackWindow> windows;
    private final AttackRunner runner = new AttackRunner();
    private final JButton shortcut = new JButton();
    private boolean edited;
    private boolean populated;

    private final JPanel root;

    // Attack chrome.
    private final JComboBox<ModeChoice> attackTypeCombo;
    private final JButton startButton = new JButton("Start attack");
    private final JSpinner threadsSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 100, 1));
    private final JSpinner retriesSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 10, 1));
    private final JSpinner rateSpinner = new JSpinner(new SpinnerNumberModel(0.0,0.0,100000.0,1.0));
    private final JTextField targetField = new JTextField();
    private final JLabel emptyHint = new JLabel(
            "Right-click a request in Proxy history or Repeater and choose Send to Viper.");
    private final JCheckBox updateContentLength = new JCheckBox("Update Content-Length", true);

    // Grep - Match: one needle per line; each becomes a results-table column.
    private final JTextArea grepMatchArea = new JTextArea(3, 20);
    private final JCheckBox grepCaseSensitive = new JCheckBox("Case sensitive", false);

    // Editable request editor holding the §-marked request.
    private final HttpRequestEditor requestEditor;
    private HttpService currentService;

    // Payloads panel.
    private final JComboBox<String> positionSelector = new JComboBox<>();
    private final CardLayout payloadCards = new CardLayout();
    private final JPanel payloadCardPanel = new JPanel(payloadCards);
    private final List<PayloadSetPanel> payloadPanels = new ArrayList<>();
    private final JLabel payloadCountLabel = new JLabel("0");
    private final JLabel requestCountLabel = new JLabel("0");
    private double requestFraction = 0.65;
    private int preferredSetIndex;
    private boolean rebuilding = false;

    private static final int PREVIEW_MAX_REQUESTS = 200;
    private static final int PREVIEW_SHOWN = 30;

    public ViperTab(MontoyaApi api) {
        this(api, new ArrayList<>());
    }

    ViperTab(MontoyaApi api, List<AttackWindow> windows) {
        this.windows = windows;
        this.api = api;
        this.requestEditor = api.userInterface().createHttpRequestEditor();
        this.attackTypeCombo = new JComboBox<>();
        this.root = new JPanel(new BorderLayout());

        buildUi();
        DraftEdits.watch(targetField, () -> edited = true);
        attackTypeCombo.addItemListener(e -> edited = true);
        api.userInterface().applyThemeToComponent(root);
    }

    boolean hasWork() {
        return populated || edited || requestEditor.isModified() || !markedText().isBlank();
    }

    void markEdited() { edited = true; }

    String tabTooltip() {
        HttpRequest request = requestEditor.getRequest();
        String method = request == null ? "" : java.util.Objects.toString(request.method(), "");
        String description = (method + " " + targetField.getText()).strip();
        return description.isEmpty() ? "Blank draft" : description;
    }

    void configureShortcut(Runnable change) {
        shortcut.addActionListener(e -> change.run());
    }

    void showShortcut(String binding) {
        shortcut.setText("Send to Viper shortcut: " + binding);
        emptyHint.setText("From Proxy history or Repeater, choose Send to Viper (" + binding + ").");
    }

    public Component uiComponent() {
        return root;
    }

    /** Cancel any running attacks and close their windows; call on unload. */
    public void shutdown() {
        if(!SwingUtilities.isEventDispatchThread()) {SwingUtilities.invokeLater(this::shutdown);return;}
        for (AttackWindow window : List.copyOf(windows)) {
            window.dispose();
        }
        windows.clear();
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private void buildUi() {
        JPanel request = new JPanel(new BorderLayout());
        JToggleButton sidebarButton = new JToggleButton();
        sidebarButton.setSelected(true);
        sidebarButton.setContentAreaFilled(false);
        sidebarButton.setMargin(new Insets(2, 4, 2, 4));
        updateSidebarButton(sidebarButton);
        JPanel editorColumn = new JPanel(new BorderLayout());
        editorColumn.add(buildAttackBar(), BorderLayout.NORTH);
        editorColumn.add(buildPositionsPanel(), BorderLayout.CENTER);
        request.add(editorColumn, BorderLayout.CENTER);

        JPanel edge = new JPanel(new BorderLayout());
        edge.add(sidebarButton, BorderLayout.NORTH);
        request.add(edge, BorderLayout.EAST);

        JTabbedPane sidebar = new JTabbedPane();
        sidebar.addTab("Payloads", new JScrollPane(buildPayloadsPanel()));
        sidebar.addTab("Settings", new JScrollPane(buildSettingsPanel()));
        sidebar.setMinimumSize(new Dimension(180, 0));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, request, sidebar) {
            private boolean firstLayout = true;

            @Override
            public void doLayout() {
                if (firstLayout && getWidth() > getDividerSize()) {
                    firstLayout = false;
                    setDividerLocation(0.65);
                }
                super.doLayout();
            }
        };
        split.setResizeWeight(0.65);
        split.setContinuousLayout(true);
        int dividerSize = split.getDividerSize();
        sidebarButton.addActionListener(e -> {
            if (sidebarButton.isSelected()) {
                split.setRightComponent(sidebar);
                split.setDividerSize(dividerSize);
                split.setDividerLocation(requestFraction);
            } else {
                int available = split.getWidth() - dividerSize;
                if (available > 0) {
                    requestFraction = Math.clamp((double) split.getDividerLocation() / available, 0, 1);
                }
                split.setRightComponent(null);
                split.setDividerSize(0);
            }
            updateSidebarButton(sidebarButton);
        });
        root.add(split, BorderLayout.CENTER);
    }

    private static void updateSidebarButton(JToggleButton button) {
        String action = button.isSelected() ? "Hide sidebar" : "Show sidebar";
        button.setText(button.isSelected() ? "›" : "‹");
        button.setToolTipText(action);
        button.getAccessibleContext().setAccessibleName(action);
    }

    private JComponent buildSettingsPanel() {
        JPanel options=new JPanel(new BorderLayout());
        JPanel basic=new JPanel(new FlowLayout(FlowLayout.LEFT));
        basic.add(new JLabel("Concurrency:")); basic.add(threadsSpinner);
        basic.add(new JLabel("Requests/second (0 = unlimited):")); basic.add(rateSpinner);
        javax.swing.JToggleButton expand=new javax.swing.JToggleButton("Advanced"); basic.add(expand);
        JPanel advanced=new JPanel(new BorderLayout());
        JPanel retry=new JPanel(new FlowLayout(FlowLayout.LEFT)); retry.add(updateContentLength);
        retry.add(new JLabel("Extra retries (may repeat server effects):")); retry.add(retriesSpinner);
        advanced.add(retry,BorderLayout.NORTH); advanced.add(buildGrepPanel(),BorderLayout.CENTER); advanced.setVisible(false);
        expand.addActionListener(e -> advanced.setVisible(expand.isSelected()));
        options.add(basic,BorderLayout.NORTH); options.add(advanced,BorderLayout.CENTER);
        DraftEdits.watch(options, () -> edited = true);
        JPanel footer = new JPanel(new BorderLayout(0, 4));
        footer.add(shortcut, BorderLayout.NORTH);
        String version = ViperTab.class.getPackage().getImplementationVersion();
        JLabel buildLabel = new JLabel(version == null ? "Viper development build" : "Viper " + version);
        footer.add(buildLabel, BorderLayout.SOUTH);
        options.add(footer, BorderLayout.SOUTH);
        return options;
    }

    // Grep-Match config: needles entered here (one per line) become per-response
    // columns in the attack window, so an anomalous response is spotted at a
    // glance rather than by eyeballing status/length.
    private JComponent buildGrepPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 2));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 8, 8, 8),
                BorderFactory.createTitledBorder("Grep - Match (one match string per line; each adds a results column)")));
        grepMatchArea.setToolTipText(
                "e.g. \"Welcome\", \"Invalid\", \"error\" — any response containing the string is flagged.");
        JScrollPane scroll = new JScrollPane(grepMatchArea);
        scroll.setPreferredSize(new Dimension(100, 64));
        panel.add(scroll, BorderLayout.CENTER);
        JPanel east = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        east.add(grepCaseSensitive);
        panel.add(east, BorderLayout.SOUTH);
        return panel;
    }

    private GrepMatcher buildGrepMatcher() {
        List<String> needles = new ArrayList<>();
        for (String line : grepMatchArea.getText().split("\n", -1)) {
            String trimmed = line.strip();
            if (!trimmed.isEmpty()) {
                needles.add(trimmed);
            }
        }
        return new GrepMatcher(needles, grepCaseSensitive.isSelected());
    }

    private JComponent buildAttackBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 6));
        bar.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));

        JPanel row1 = new JPanel(new BorderLayout(8, 0));
        for (AttackMode mode : AttackMode.values()) {
            attackTypeCombo.addItem(new ModeChoice(mode));
        }
        attackTypeCombo.addActionListener(e -> onPositionsChanged());
        row1.add(attackTypeCombo, BorderLayout.CENTER);

        JPanel runButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        startButton.addActionListener(e -> startAttack());
        runButtons.add(startButton);
        row1.add(runButtons, BorderLayout.EAST);
        bar.add(row1, BorderLayout.NORTH);

        JPanel row2 = new JPanel(new BorderLayout(8, 0));
        JLabel targetLabel = new JLabel("Target");
        targetLabel.setLabelFor(targetField);
        row2.add(targetLabel, BorderLayout.WEST);
        targetField.setEditable(true);
        targetField.setToolTipText("http(s)://host:port — actual connection destination. Host header is edited separately in the request.");
        row2.add(targetField, BorderLayout.CENTER);
        updateContentLength.setToolTipText(
                "Recompute Content-Length from the payload-spliced body (uncheck to send a malformed length).");
        bar.add(row2, BorderLayout.SOUTH);
        return bar;
    }

    private JComponent buildPositionsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(4, 8, 8, 4),
                BorderFactory.createTitledBorder("Positions")));

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        JButton addButton = new JButton("Add §");
        addButton.addActionListener(e -> addMarker());
        JButton clearButton = new JButton("Clear §");
        clearButton.addActionListener(e -> clearMarkers());
        JButton autoButton = new JButton("Auto §");
        autoButton.addActionListener(e -> autoMark());
        toolbar.add(addButton);
        toolbar.add(clearButton);
        toolbar.add(autoButton);
        JPanel aboveEditor = new JPanel(new BorderLayout(0, 4));
        aboveEditor.add(toolbar, BorderLayout.NORTH);
        aboveEditor.add(emptyHint, BorderLayout.SOUTH);
        panel.add(aboveEditor, BorderLayout.NORTH);

        panel.add(requestEditor.uiComponent(), BorderLayout.CENTER);
        panel.setMinimumSize(new Dimension(320, 260));
        panel.setPreferredSize(new Dimension(640, 460));
        return panel;
    }

    private JComponent buildPayloadsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(4, 4, 8, 8),
                BorderFactory.createTitledBorder("Payloads")));

        JPanel header = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0; c.gridy = 0; c.weightx = 0;
        header.add(new JLabel("Payload position:"), c);
        c.gridx = 1; c.weightx = 1;
        positionSelector.addActionListener(e -> {
            if (!rebuilding) {
                preferredSetIndex = positionSelector.getSelectedIndex();
                showSelectedPayloadCard();
                updateCounts();
            }
        });
        header.add(positionSelector, c);

        c.gridx = 0; c.gridy = 1; c.weightx = 0;
        header.add(new JLabel("Payload count:"), c);
        c.gridx = 1; c.weightx = 1;
        header.add(payloadCountLabel, c);

        c.gridx = 0; c.gridy = 2; c.weightx = 0;
        header.add(new JLabel("Request count:"), c);
        c.gridx = 1; c.weightx = 1;
        header.add(requestCountLabel, c);

        panel.add(header, BorderLayout.NORTH);
        panel.add(payloadCardPanel, BorderLayout.CENTER);

        JButton preview = new JButton("Preview payloads");
        preview.addActionListener(e -> previewRequests());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        south.add(preview);
        panel.add(south, BorderLayout.SOUTH);

        rebuildPayloadArea();
        panel.setMinimumSize(new Dimension(300, 260));
        panel.setPreferredSize(new Dimension(420, 460));
        return panel;
    }

    // ------------------------------------------------------------------
    // Request loading + markers
    // ------------------------------------------------------------------

    public void loadRequest(HttpRequest request) {
        if (SwingUtilities.isEventDispatchThread()) {
            doLoadRequest(request);
        } else {
            SwingUtilities.invokeLater(() -> doLoadRequest(request));
        }
    }

    private void doLoadRequest(HttpRequest request) {
        populated = true;
        payloadPanels.clear();
        preferredSetIndex = 0;
        requestEditor.setRequest(request);
        emptyHint.setVisible(false);
        currentService = request.httpService();
        targetField.setText(targetFor(currentService));
        onPositionsChanged();
    }

    private static String targetFor(HttpService service) {
        if (service == null) {
            return "";
        }
        String scheme = service.secure() ? "https" : "http";
        return scheme + "://" + service.host() + ":" + service.port();
    }

    private String markedText() {
        HttpRequest current = requestEditor.getRequest();
        return current == null ? "" : current.toString();
    }

    private void setEditorText(String text) {
        HttpRequest request = currentService != null
                ? HttpRequest.httpRequest(currentService, text)
                : HttpRequest.httpRequest(text);
        requestEditor.setRequest(request);
    }

    private void addMarker() {
        Optional<Selection> selection = requestEditor.selection();
        if (selection.isEmpty()) {
            JOptionPane.showMessageDialog(root,
                    "Select some text in the request first, then click \"Add §\".",
                    "Add payload position", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Range range = selection.get().offsets();
        setEditorText(PayloadMarkers.wrapSelection(
                markedText(), range.startIndexInclusive(), range.endIndexExclusive()));
        onPositionsChanged();
    }

    private void clearMarkers() {
        setEditorText(PayloadMarkers.strip(markedText()));
        onPositionsChanged();
    }

    private void autoMark() {
        setEditorText(PayloadMarkers.autoMark(PayloadMarkers.strip(markedText())));
        onPositionsChanged();
    }

    private void onPositionsChanged() {
        rebuildPayloadArea();
        updateCounts();
    }

    // ------------------------------------------------------------------
    // Payloads panel (position selector + cards)
    // ------------------------------------------------------------------

    private AttackMode mode() {
        return attackTypeCombo.getItemAt(attackTypeCombo.getSelectedIndex()).mode();
    }

    private int payloadSetCount(int positions) {
        return switch (mode()) {
            case SNIPER, BATTERING_RAM -> 1;
            case PITCHFORK, CLUSTER_BOMB -> Math.max(1, positions);
        };
    }

    private void rebuildPayloadArea() {
        int positions = PayloadMarkers.countPositions(markedText());
        int needed = payloadSetCount(positions);

        while (payloadPanels.size() < needed) {
            PayloadSetPanel panel = new PayloadSetPanel(api, "Payload set " + (payloadPanels.size() + 1));
            DraftEdits.watch(panel.component(), () -> edited = true);
            payloadPanels.add(panel);
        }
        // Inactive panels retain their editor and processing-rule models until the next load.

        payloadCardPanel.removeAll();
        for (int i = 0; i < needed; i++) {
            payloadCardPanel.add(payloadPanels.get(i).component(), "card" + i);
        }

        rebuilding = true;
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        if (mode() == AttackMode.SNIPER || mode() == AttackMode.BATTERING_RAM) {
            model.addElement("All payload positions");
        } else {
            for (int i = 0; i < needed; i++) {
                model.addElement("Position " + (i + 1));
            }
        }
        positionSelector.setModel(model);
        positionSelector.setSelectedIndex(Math.min(preferredSetIndex, needed - 1));
        rebuilding = false;

        showSelectedPayloadCard();
        api.userInterface().applyThemeToComponent(payloadCardPanel);
        payloadCardPanel.revalidate();
        payloadCardPanel.repaint();
    }

    private void showSelectedPayloadCard() {
        int index = Math.max(0, positionSelector.getSelectedIndex());
        if (mode() == AttackMode.SNIPER || mode() == AttackMode.BATTERING_RAM) {
            index = 0;
        }
        payloadCards.show(payloadCardPanel, "card" + index);
    }

    private void updateCounts() {
        try {
            AttackConfig config = buildConfig();
            int selected = Math.max(0, positionSelector.getSelectedIndex());
            int setIndex = (mode() == AttackMode.SNIPER || mode() == AttackMode.BATTERING_RAM)
                    ? 0 : selected;
            long payloadCount = setIndex < config.payloadSets().size()
                    ? config.payloadSets().get(setIndex).estimatedCount() : 0;
            payloadCountLabel.setText(payloadCount < 0 ? "unknown" : String.valueOf(payloadCount));
            long requestCount = computeRequestCount(config);
            requestCountLabel.setText(requestCount < 0 ? "unknown" : String.valueOf(requestCount));
        } catch (RuntimeException ex) {
            payloadCountLabel.setText("0");
            requestCountLabel.setText("0");
        }
    }

    private long computeRequestCount(AttackConfig config) {
        return runner.count(config);
    }

    // ------------------------------------------------------------------
    // Config building (shared by preview + attack)
    // ------------------------------------------------------------------

    AttackConfig buildConfig() {
        String marked = markedText();
        if (marked.isEmpty()) {
            throw new IllegalStateException("Load a request first.");
        }
        PayloadMarkers.Marked parsed = PayloadMarkers.parse(marked);
        if (parsed.positions().isEmpty()) {
            throw new IllegalStateException("Add at least one payload position (select text, then Add §).");
        }
        int needed = payloadSetCount(parsed.positions().size());
        while (payloadPanels.size() < needed) {
            PayloadSetPanel panel = new PayloadSetPanel(api, "Payload set " + (payloadPanels.size() + 1));
            DraftEdits.watch(panel.component(), () -> edited = true);
            payloadPanels.add(panel);
        }

        List<PayloadSet> sets = new ArrayList<>();
        for (int i = 0; i < needed; i++) {
            sets.add(payloadPanels.get(i).buildPayloadSet("set" + (i + 1)));
        }
        return new AttackConfig(parsed.base(), parsed.positions(), sets, mode());
    }

    // ------------------------------------------------------------------
    // Preview (generation only)
    // ------------------------------------------------------------------

    private void previewRequests() {
        final AttackConfig config;
        try {
            config = buildConfig();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(root, ex.getMessage(), "Preview",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JTextArea area = new JTextArea(20, 70);
        area.setEditable(false);
        area.setText("Generating preview…");
        JScrollPane scroll = new JScrollPane(area);

        new javax.swing.SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return formatPreview(config, runner.generateRequests(config, PREVIEW_MAX_REQUESTS));
            }

            @Override
            protected void done() {
                try {
                    area.setText(get());
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    area.setText("Could not generate requests: " + cause.getMessage());
                }
                area.setCaretPosition(0);
            }
        }.execute();

        JOptionPane.showMessageDialog(root, scroll, "Preview generated requests",
                JOptionPane.PLAIN_MESSAGE);
    }

    private String formatPreview(AttackConfig config, List<String> requests) {
        StringBuilder sb = new StringBuilder();
        sb.append("Mode: ").append(config.mode()).append('\n');
        sb.append("Positions: ").append(config.positions().size()).append('\n');
        boolean capped = requests.size() >= PREVIEW_MAX_REQUESTS;
        sb.append("Generated (preview): ").append(requests.size())
                .append(capped ? " (capped)" : "").append("\n\n");
        int shown = Math.min(requests.size(), PREVIEW_SHOWN);
        for (int i = 0; i < shown; i++) {
            sb.append("── request ").append(i + 1).append(" ──\n");
            sb.append(requests.get(i)).append("\n\n");
        }
        if (requests.size() > shown) {
            sb.append("… ").append(requests.size() - shown).append(" more not shown.\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Start attack — opens a separate results window
    // ------------------------------------------------------------------

    private void startAttack() {
        final AttackConfig config;
        try {
            config = buildConfig();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(root, ex.getMessage(), "Start attack",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (currentService == null) {
            JOptionPane.showMessageDialog(root, "No target — send a request to Viper first.",
                    "Start attack", JOptionPane.WARNING_MESSAGE);
            return;
        }

        HttpService destination;
        try {
            java.net.URI uri=java.net.URI.create(targetField.getText().trim());
            if(uri.getHost()==null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null || !(uri.getPath()==null || uri.getPath().isEmpty() || uri.getPath().equals("/"))) throw new IllegalArgumentException("Use http(s)://host:port without a path");
            boolean secure=uri.getScheme().equals("https"); int port=uri.getPort()<0?(secure?443:80):uri.getPort();
            if(port<1 || port>65535)throw new IllegalArgumentException("Port must be 1–65535");
            destination=HttpService.httpService(uri.getHost(),port,secure);
        } catch(IllegalArgumentException e) {JOptionPane.showMessageDialog(root,e.getMessage(),"Destination",JOptionPane.ERROR_MESSAGE);return;}
        int threads = (Integer) threadsSpinner.getValue();
        int retries = (Integer) retriesSpinner.getValue();
        AttackWindow window = new AttackWindow(
                api, config, destination, threads, updateContentLength.isSelected(),
                buildGrepMatcher(), retries);
        window.setRate(((Number)rateSpinner.getValue()).doubleValue());
        windows.removeIf(AttackWindow::isDisposed);
        // A result can outlive its draft. Capture only the extension-wide registry.
        List<AttackWindow> registry = windows;
        window.onClose(() -> registry.remove(window));
        windows.add(window);
        window.open();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private record ModeChoice(AttackMode mode) {
        @Override
        public String toString() {
            return switch (mode) {
                case SNIPER -> "Sniper attack";
                case BATTERING_RAM -> "Battering ram attack";
                case PITCHFORK -> "Pitchfork attack";
                case CLUSTER_BOMB -> "Cluster bomb attack";
            };
        }
    }
}
