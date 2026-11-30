package com.viper.ui;

import com.viper.engine.payload.EncodingScheme;
import com.viper.engine.payload.HashAlgorithm;
import com.viper.engine.payload.PayloadProcessor;

import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * The "Payload processing" section: an ordered, reorderable, toggleable list of
 * {@link ProcessingRule}s, plus the final "URL-encode these characters" field.
 * Rules apply in list order; {@link #buildProcessors()} yields the enabled ones
 * as engine processors.
 */
final class ProcessingRulesPanel {

    private final JPanel root = new JPanel(new BorderLayout(4, 4));
    private final DefaultListModel<ProcessingRule> model = new DefaultListModel<>();
    private final JList<ProcessingRule> list = new JList<>(model);
    private final JTextField urlEncodeField = new JTextField(12);

    ProcessingRulesPanel() {
        JPanel content = new JPanel(new BorderLayout(4, 4));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(5);

        content.add(new JScrollPane(list), BorderLayout.CENTER);
        content.add(buildButtons(), BorderLayout.EAST);
        content.add(buildEncodeRow(), BorderLayout.SOUTH);
        content.setVisible(false);

        JToggleButton disclosure = new JToggleButton("Processing rules (0)");
        disclosure.setHorizontalAlignment(SwingConstants.LEADING);
        disclosure.setIcon(UIManager.getIcon("Tree.collapsedIcon"));
        disclosure.setSelectedIcon(UIManager.getIcon("Tree.expandedIcon"));
        disclosure.addActionListener(e -> content.setVisible(disclosure.isSelected()));
        model.addListDataListener(new ListDataListener() {
            private void updateCount() {
                disclosure.setText("Processing rules (" + model.size() + ")");
            }
            public void intervalAdded(ListDataEvent e) { updateCount(); }
            public void intervalRemoved(ListDataEvent e) { updateCount(); }
            public void contentsChanged(ListDataEvent e) { }
        });
        root.add(disclosure, BorderLayout.NORTH);
        root.add(content, BorderLayout.CENTER);
    }

    JComponent component() {
        return root;
    }

    /** Enabled rules, in order, as engine processors. */
    List<PayloadProcessor> buildProcessors() {
        List<PayloadProcessor> processors = new ArrayList<>();
        for (int i = 0; i < model.size(); i++) {
            ProcessingRule rule = model.get(i);
            if (rule.enabled) {
                processors.add(rule.toProcessor());
            }
        }
        return processors;
    }

    /** Characters to URL-encode after all processing rules. */
    String urlEncodeChars() {
        return urlEncodeField.getText();
    }

    // ------------------------------------------------------------------
    // Buttons
    // ------------------------------------------------------------------

    private JComponent buildButtons() {
        JPanel panel = new JPanel(new GridLayout(0, 1, 0, 4));

        JButton add = new JButton("Add ▾");
        add.addActionListener(e -> showAddMenu(add));
        JButton edit = new JButton("Edit");
        edit.addActionListener(e -> editSelected());
        JButton toggle = new JButton("Enable/Disable");
        toggle.addActionListener(e -> toggleSelected());
        JButton remove = new JButton("Remove");
        remove.addActionListener(e -> removeSelected());
        JButton up = new JButton("Up");
        up.addActionListener(e -> move(-1));
        JButton down = new JButton("Down");
        down.addActionListener(e -> move(1));

        panel.add(add);
        panel.add(edit);
        panel.add(toggle);
        panel.add(remove);
        panel.add(up);
        panel.add(down);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.add(panel, BorderLayout.NORTH);
        return wrap;
    }

    private JComponent buildEncodeRow() {
        JPanel row = new JPanel(new BorderLayout(4, 0));
        row.add(new JLabel("URL-encode these characters:"), BorderLayout.WEST);
        row.add(urlEncodeField, BorderLayout.CENTER);
        return row;
    }

    private void showAddMenu(Component anchor) {
        JPopupMenu menu = new JPopupMenu();
        for (ProcessingRule.Type type : ProcessingRule.Type.values()) {
            JMenuItem item = new JMenuItem(type.toString());
            item.addActionListener(e -> {
                ProcessingRule rule = new ProcessingRule(type);
                if (configure(rule)) {
                    model.addElement(rule);
                }
            });
            menu.add(item);
        }
        menu.show(anchor, 0, anchor.getHeight());
    }

    private void editSelected() {
        int i = list.getSelectedIndex();
        if (i < 0) {
            return;
        }
        ProcessingRule rule = model.get(i);
        if (configure(rule)) {
            model.set(i, rule);  // refresh render
        }
    }

    private void toggleSelected() {
        int i = list.getSelectedIndex();
        if (i < 0) {
            return;
        }
        ProcessingRule rule = model.get(i);
        rule.enabled = !rule.enabled;
        model.set(i, rule);
    }

    private void removeSelected() {
        int i = list.getSelectedIndex();
        if (i >= 0) {
            model.remove(i);
        }
    }

    private void move(int delta) {
        int i = list.getSelectedIndex();
        int j = i + delta;
        if (i < 0 || j < 0 || j >= model.size()) {
            return;
        }
        ProcessingRule rule = model.remove(i);
        model.add(j, rule);
        list.setSelectedIndex(j);
    }

    // ------------------------------------------------------------------
    // Per-type configuration dialog
    // ------------------------------------------------------------------

    private boolean configure(ProcessingRule rule) {
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));

        JTextField text1 = new JTextField(rule.text1, 16);
        JTextField text2 = new JTextField(rule.text2, 16);
        JSpinner offset = new JSpinner(new SpinnerNumberModel(rule.offset, 0, Integer.MAX_VALUE, 1));
        JSpinner length = new JSpinner(new SpinnerNumberModel(rule.length, 0, Integer.MAX_VALUE, 1));
        JComboBox<EncodingScheme> scheme = new JComboBox<>(EncodingScheme.values());
        scheme.setSelectedItem(rule.scheme);
        JComboBox<HashAlgorithm> hash = new JComboBox<>(HashAlgorithm.values());
        hash.setSelectedItem(rule.hash);

        switch (rule.type) {
            case ADD_PREFIX -> { form.add(new JLabel("Prefix:")); form.add(text1); }
            case ADD_SUFFIX -> { form.add(new JLabel("Suffix:")); form.add(text1); }
            case SKIP_IF_MATCHES -> { form.add(new JLabel("Regex:")); form.add(text1); }
            case MATCH_REPLACE -> {
                form.add(new JLabel("Match (regex):"));
                form.add(text1);
                form.add(new JLabel("Replace with:"));
                form.add(text2);
            }
            case SUBSTRING -> {
                form.add(new JLabel("From (offset):"));
                form.add(offset);
                form.add(new JLabel("Length:"));
                form.add(length);
            }
            case ENCODE, DECODE -> { form.add(new JLabel("Scheme:")); form.add(scheme); }
            case HASH -> { form.add(new JLabel("Algorithm:")); form.add(hash); }
        }

        int result = JOptionPane.showConfirmDialog(
                root, form, rule.type.toString(), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return false;
        }

        rule.text1 = text1.getText();
        rule.text2 = text2.getText();
        rule.offset = (Integer) offset.getValue();
        rule.length = (Integer) length.getValue();
        rule.scheme = (EncodingScheme) scheme.getSelectedItem();
        rule.hash = (HashAlgorithm) hash.getSelectedItem();

        // Validate any regex up front so bad rules fail here, not at preview.
        if (rule.type == ProcessingRule.Type.MATCH_REPLACE
                || rule.type == ProcessingRule.Type.SKIP_IF_MATCHES) {
            try {
                java.util.regex.Pattern.compile(rule.text1);
            } catch (RuntimeException ex) {
                JOptionPane.showMessageDialog(root, "Invalid regex: " + ex.getMessage(),
                        "Invalid rule", JOptionPane.ERROR_MESSAGE);
                return false;
            }
        }
        return true;
    }
}
