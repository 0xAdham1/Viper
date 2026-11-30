package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.requests.HttpRequest;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** An EDT-owned collection of complete setup views. Result windows belong to the extension. */
final class DraftWorkspace {
    private final MontoyaApi api;
    private final JTabbedPane tabs = new JTabbedPane() {
        @Override public String getToolTipText(MouseEvent event) {
            int index = indexAtLocation(event.getX(), event.getY());
            return index < 0 ? null : getToolTipTextAt(index);
        }

        @Override public String getToolTipTextAt(int index) {
            if (index >= 0 && index < drafts.size()) return drafts.get(index).tabTooltip();
            return super.getToolTipTextAt(index);
        }
    };
    private long nextNumber = 1;
    private final List<ViperTab> drafts = new ArrayList<>();
    private final List<AttackWindow> results = new ArrayList<>();
    private final Consumer<String> rebind;
    private String binding = "Unassigned";

    public DraftWorkspace(MontoyaApi api, Consumer<String> rebind) {
        this.api = api;
        this.rebind = rebind;
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        addBlank();
        JButton add = new JButton("+");
        add.setToolTipText("New draft");
        add.getAccessibleContext().setAccessibleName("New draft");
        add.setMargin(new Insets(0, 5, 0, 5));
        add.addActionListener(e -> addBlank());
        tabs.addTab("", null);
        tabs.setEnabledAt(1, false);
        tabs.setTabComponentAt(1, add);
    }

    public JTabbedPane component() { return tabs; }

    private ViperTab addBlank() {
        ViperTab draft = new ViperTab(api, results);
        JPanel page = new JPanel(new BorderLayout());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        String number = Long.toString(nextNumber++);
        JButton rename = new JButton("Rename");
        rename.addActionListener(e -> {
            int index = drafts.indexOf(draft);
            String name = JOptionPane.showInputDialog(page, "Draft name", page.getName());
            if (name != null && !name.isBlank()) {
                page.setName(name.strip());
                tabs.setTitleAt(index, number + " · " + page.getName());
                draft.markEdited();
            }
        });
        JButton close = new JButton("Close");
        close.addActionListener(e -> {
            if (draft.hasWork() && JOptionPane.showConfirmDialog(page, "Discard this draft?",
                    "Close draft", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            int index = drafts.indexOf(draft);
            drafts.remove(index);
            tabs.remove(page);
            if (drafts.isEmpty()) addBlank();
            else tabs.setSelectedIndex(Math.min(index, drafts.size() - 1));
        });
        actions.add(rename);
        actions.add(close);
        page.add(actions, BorderLayout.NORTH);
        page.add(draft.uiComponent(), BorderLayout.CENTER);
        api.userInterface().applyThemeToComponent(actions);
        int index = drafts.size();
        page.setName("");
        drafts.add(draft);
        tabs.insertTab(number, null, page, "Blank draft", index);
        tabs.setSelectedComponent(page);
        draft.configureShortcut(() -> {
            String value = JOptionPane.showInputDialog(page, "Send to Viper shortcut", binding);
            if (value != null && !value.isBlank()) rebind.accept(value.strip());
        });
        draft.showShortcut(binding);
        return draft;
    }

    public void showShortcut(String value) {
        binding = value;
        drafts.forEach(draft -> draft.showShortcut(value));
    }

    void receive(HttpRequest request) {
        ViperTab draft = drafts.stream().filter(candidate -> !candidate.hasWork()).findFirst()
                .orElseGet(this::addBlank);
        draft.loadRequest(request);
        int index = drafts.indexOf(draft);
        tabs.setSelectedIndex(index);
    }

    public void shutdown() {
        for (AttackWindow result : List.copyOf(results)) result.dispose();
        results.clear();
    }
}
