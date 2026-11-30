package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import com.viper.engine.PayloadSet;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SetupWorkspaceTest {
    @Test
    void preservesIndependentDraftsForOneLoadedRequest() throws Exception {
        SwingUtilities.invokeAndWait(this::exerciseWorkspace);
    }

    private void exerciseWorkspace() {
        MontoyaApi api = mock(MontoyaApi.class, RETURNS_DEEP_STUBS);
        HttpRequestEditor editor = api.userInterface().createHttpRequestEditor();
        JTextArea message = new JTextArea();
        when(editor.uiComponent()).thenReturn(message);
        HttpRequest request = mock(HttpRequest.class);
        when(request.toString()).thenReturn("GET /?q=§demo§&page=§1§ HTTP/1.1\r\nHost: localhost\r\n\r\n");
        doAnswer(call -> {
            HttpRequest loaded = call.getArgument(0);
            message.setText(loaded.toString());
            when(editor.getRequest()).thenReturn(loaded);
            return null;
        }).when(editor).setRequest(any());

        ViperTab tab = new ViperTab(api);
        JLabel hint = children(tab.uiComponent()).filter(c -> c instanceof JLabel label
                && "Right-click a request in Proxy history or Repeater and choose Send to Viper."
                    .equals(label.getText())).map(JLabel.class::cast).findFirst().orElseThrow();
        assertTrue(hint.isVisible());
        assertTrue(message.getText().isEmpty());
        tab.loadRequest(request);
        assertFalse(hint.isVisible());
        JSplitPane split = first(tab.uiComponent(), JSplitPane.class);
        split.setSize(1366, 768);
        split.doLayout();
        assertEquals(0.65, split.getDividerLocation() / 1366.0, 0.02);
        JTabbedPane sidebar = first(split.getRightComponent(), JTabbedPane.class);
        assertEquals("Payloads", sidebar.getTitleAt(sidebar.getSelectedIndex()));
        JComboBox<?> mode = first(split.getLeftComponent(), JComboBox.class);
        var labels = java.util.stream.IntStream.range(0, mode.getItemCount())
                .mapToObj(i -> mode.getItemAt(i).toString()).toList();
        assertEquals(List.of("Sniper attack", "Battering ram attack", "Pitchfork attack", "Cluster bomb attack"), labels);
        assertEquals("Sniper attack", mode.getSelectedItem().toString());
        mode.setSelectedIndex(labels.indexOf("Pitchfork attack"));
        JComboBox<?> position = first(sidebar, JComboBox.class);
        Component firstSet = card(sidebar, "Payload set 1");
        Component secondSet = card(sidebar, "Payload set 2");

        JTextField entry = first(firstSet, JTextField.class);
        entry.setText("alpha");
        JButton add = button(firstSet, "Add");
        assertSame(entry.getParent(), add.getParent());
        entry.postActionEvent();
        assertEquals("", entry.getText());
        add.doClick(); // empty input leaves the single item intact
        entry.setText("unsaved");
        JToggleButton disclosure = disclosure(firstSet);
        assertEquals("Processing rules (0)", disclosure.getText());
        assertFalse(disclosure.isSelected());
        assertTrue(disclosure.isFocusable());
        assertNotNull(disclosure.getInputMap().get(KeyStroke.getKeyStroke("pressed SPACE")));
        disclosure.doClick();
        rule(firstSet, ProcessingRule.Type.ADD_PREFIX, "first-");
        rule(firstSet, ProcessingRule.Type.ADD_SUFFIX, "-disabled");
        JList<?> rules = ruleList(firstSet);
        rules.setSelectedIndex(1);
        button(disclosure.getParent(), "Enable/Disable").doClick();
        assertEquals("Processing rules (2)", disclosure.getText());
        disclosure.doClick();
        assertFalse(disclosure.isSelected());
        disclosure.doClick();
        assertEquals("Processing rules (2)", disclosure.getText());
        ProcessingRule suffix = (ProcessingRule) rules.getModel().getElementAt(1);
        assertEquals("-disabled", suffix.text1);
        assertFalse(suffix.enabled);
        button(disclosure.getParent(), "Remove").doClick();
        assertEquals("Processing rules (1)", disclosure.getText());

        position.setSelectedIndex(1);
        JComboBox<?> generator = first(secondSet, JComboBox.class);
        for (int i = 0; i < generator.getItemCount(); i++) {
            if ("Character blocks".equals(generator.getItemAt(i).toString())) generator.setSelectedIndex(i);
        }
        JTextField base = children(secondSet).filter(JTextField.class::isInstance)
                .map(JTextField.class::cast).filter(f -> "ABC".equals(f.getText())).findFirst().orElseThrow();
        base.setText("beta");
        rule(secondSet, ProcessingRule.Type.ADD_SUFFIX, "-second");
        assertDrafts(tab);

        sidebar.setSelectedIndex(1);
        JToggleButton toggle = first(split.getLeftComponent(), JToggleButton.class);
        assertTrue(toggle.isFocusable());
        assertNotNull(toggle.getInputMap().get(KeyStroke.getKeyStroke("pressed SPACE")));
        assertEquals("Hide sidebar", toggle.getAccessibleContext().getAccessibleName());
        toggle.doClick();
        assertEquals("Show sidebar", toggle.getAccessibleContext().getAccessibleName());
        assertEquals("Show sidebar", toggle.getToolTipText());
        assertNull(split.getRightComponent());
        split.setSize(990, 660);
        split.doLayout();
        assertTrue(split.getLeftComponent().getWidth() >= 980);
        toggle.doClick();
        split.doLayout();
        assertSame(sidebar, split.getRightComponent());
        assertEquals("Settings", sidebar.getTitleAt(sidebar.getSelectedIndex()));
        sidebar.setSelectedIndex(0);
        assertEquals(1, position.getSelectedIndex());
        assertDrafts(tab);

        mode.setSelectedIndex(labels.indexOf("Sniper attack"));
        assertEquals(1, position.getItemCount());
        assertEquals(0, position.getSelectedIndex());
        assertEquals("1", valueBeside(sidebar, "Payload count:"));
        assertEquals(1, tab.buildConfig().payloadSets().size());
        assertEquals(List.of("first-alpha"), tab.buildConfig().payloadSets().getFirst().resolve());
        mode.setSelectedIndex(labels.indexOf("Pitchfork attack"));
        assertEquals(1, position.getSelectedIndex());
        assertDrafts(tab);
        assertEquals("4", valueBeside(sidebar, "Payload count:"));
        assertEquals("unsaved", entry.getText());
        assertEquals("beta", base.getText());
        assertSame(message, editor.uiComponent());
        assertEquals(request.toString(), message.getText());

        mode.setSelectedIndex(labels.indexOf("Sniper attack"));
        position.setSelectedIndex(0); // explicitly accept the fallback
        mode.setSelectedIndex(labels.indexOf("Pitchfork attack"));
        assertEquals(0, position.getSelectedIndex());

        tab.loadRequest(request);
        assertEquals(0, position.getSelectedIndex());
        assertTrue(tab.buildConfig().payloadSets().stream().allMatch(set -> set.resolve().isEmpty()));
    }

    private static String valueBeside(Component root, String caption) {
        JLabel label = children(root).filter(c -> c instanceof JLabel l && caption.equals(l.getText()))
                .map(JLabel.class::cast).findFirst().orElseThrow();
        Container row = label.getParent();
        return ((JLabel) row.getComponent(row.getComponentZOrder(label) + 1)).getText();
    }

    private static void assertDrafts(ViperTab tab) {
        List<PayloadSet> sets = tab.buildConfig().payloadSets();
        assertEquals(2, sets.size());
        assertEquals(List.of("first-alpha"), sets.getFirst().resolve());
        assertEquals(List.of("beta-second"), sets.get(1).resolve(1));
    }

    private static JToggleButton disclosure(Component panel) {
        return children(panel).filter(c -> c instanceof JToggleButton b && b.getText() != null
                && b.getText().startsWith("Processing rules (")).map(JToggleButton.class::cast)
                .findFirst().orElseThrow();
    }

    private static JList<?> ruleList(Component panel) {
        return first(disclosure(panel).getParent(), JList.class);
    }

    private static void rule(Component panel, ProcessingRule.Type type, String text) {
        JList<?> rules = ruleList(panel);
        @SuppressWarnings("unchecked")
        DefaultListModel<ProcessingRule> model = (DefaultListModel<ProcessingRule>) rules.getModel();
        ProcessingRule rule = new ProcessingRule(type);
        rule.text1 = text;
        model.addElement(rule);
    }

    private static Component card(Component root, String title) {
        return children(root).filter(c -> c instanceof JComponent j
                && j.getBorder() instanceof javax.swing.border.TitledBorder b
                && title.equals(b.getTitle())).findFirst().orElseThrow();
    }

    static JButton button(Component root, String text) {
        return children(root).filter(c -> c instanceof JButton b && text.equals(b.getText()))
                .map(JButton.class::cast).findFirst().orElseThrow();
    }

    static <T> T first(Component root, Class<T> type) {
        return children(root).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    static Stream<Component> children(Component component) {
        return component instanceof Container container
                ? Stream.concat(Stream.of(container), Arrays.stream(container.getComponents())
                        .flatMap(SetupWorkspaceTest::children))
                : Stream.of(component);
    }
}
