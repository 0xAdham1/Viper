package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.Registration;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.ui.contextmenu.*;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.hotkey.*;
import com.viper.engine.AttackConfig;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static com.viper.ui.SetupWorkspaceTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DraftDeliveryTest {
    private MontoyaApi api;
    private final List<HttpRequestEditor> editors = new ArrayList<>();

    private void setup() {
        api = mock(MontoyaApi.class, RETURNS_DEEP_STUBS);
        when(api.userInterface().createHttpRequestEditor()).thenAnswer(call -> {
            HttpRequestEditor editor = mock(HttpRequestEditor.class);
            JTextArea view = new JTextArea();
            when(editor.uiComponent()).thenReturn(view);
            AtomicReference<HttpRequest> current = new AtomicReference<>();
            when(editor.getRequest()).thenAnswer(c -> current.get());
            doAnswer(c -> {
                HttpRequest request = c.getArgument(0);
                current.set(request);
                view.setText(request.toString());
                return null;
            }).when(editor).setRequest(any());
            editors.add(editor);
            return editor;
        });
    }

    private HttpRequest request(String host, String path) {
        HttpRequest request = mock(HttpRequest.class);
        HttpService service = mock(HttpService.class);
        when(service.host()).thenReturn(host);
        when(service.port()).thenReturn(80);
        when(request.httpService()).thenReturn(service);
        when(request.method()).thenReturn("GET");
        when(request.pathWithoutQuery()).thenReturn(path);
        when(request.toString()).thenReturn("GET " + path + "?q=§edited§ HTTP/1.1\r\nHost: " + host + "\r\n\r\n");
        return request;
    }

    @Test void menuAndReboundShortcutDeliverIndependentDrafts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            setup();
            List<HotKeyHandler> handlers = new ArrayList<>();
            List<Registration> registrations = new ArrayList<>();
            when(api.userInterface().registerHotKeyHandler(any(HotKey.class), any())).thenAnswer(c -> {
                handlers.add(c.getArgument(1));
                Registration registration = mock(Registration.class);
                when(registration.isRegistered()).thenReturn(true);
                registrations.add(registration);
                return registration;
            });
            try (var keys = mockStatic(HotKey.class);
                 var notices = mockConstruction(DeliveryNotice.class);
                 var dialogs = mockStatic(JOptionPane.class);
                 var services = mockStatic(HttpService.class)) {
                HotKey key = mock(HotKey.class);
                keys.when(() -> HotKey.hotKey(anyString(), anyString())).thenReturn(key);
                var provider = new ViperContextMenuProvider(api);
                var tabs = (JTabbedPane) provider.component();
                HttpRequest a = request("first.test", "/search");
                HttpRequest b = request("second.test", "/unsent");
                HttpRequestResponse row = mock(HttpRequestResponse.class);
                when(row.request()).thenReturn(a);
                MessageEditorHttpRequestResponse editor = mock(MessageEditorHttpRequestResponse.class, RETURNS_DEEP_STUBS);
                when(editor.requestResponse().request()).thenReturn(b);

                ContextMenuEvent history = mock(ContextMenuEvent.class);
                when(history.invocationType()).thenReturn(InvocationType.PROXY_HISTORY);
                when(history.messageEditorRequestResponse()).thenReturn(Optional.of(editor));
                when(history.selectedRequestResponses()).thenReturn(List.of(row));
                ((JMenuItem) provider.provideMenuItems(history).getFirst()).doClick(0);
                assertEquals(1, tabs.getTabCount() - 1);
                Component first = tabs.getSelectedComponent();
                JButton add = button(first, "Add");
                JTextField field = first(add.getParent(), JTextField.class);
                field.setText("alpha");
                field.postActionEvent();
                AtomicReference<AttackConfig> snapshot = new AtomicReference<>();
                HttpService originalService = a.httpService();
                services.when(() -> HttpService.httpService("first.test", 80, false)).thenReturn(originalService);
                try (var windows = mockConstruction(AttackWindow.class, (mock, context) ->
                        snapshot.set((AttackConfig) context.arguments().get(1)))) {
                    button(first, "Start attack").doClick(0);
                    AttackWindow result = windows.constructed().getFirst();
                    provider.changeShortcut("Ctrl+Alt+Y");
                    verify(registrations.getFirst()).deregister();
                    assertEquals(2, handlers.size());
                    HotKeyEvent repeater = mock(HotKeyEvent.class);
                    when(repeater.invocationType()).thenReturn(InvocationType.MESSAGE_EDITOR_REQUEST);
                    when(repeater.messageEditorRequestResponse()).thenReturn(Optional.of(editor));
                    when(repeater.selectedRequestResponses()).thenReturn(List.of(row));
                    handlers.getFirst().handle(repeater);
                    assertEquals(1, tabs.getTabCount() - 1);
                    handlers.getLast().handle(repeater);
                    assertEquals(2, tabs.getTabCount() - 1);
                    assertEquals(1, tabs.getSelectedIndex());
                    assertSame(a, editors.getFirst().getRequest());
                    assertSame(b, editors.getLast().getRequest());
                    assertEquals("GET http://first.test:80", tabs.getToolTipTextAt(0));
                    assertEquals("GET http://second.test:80", tabs.getToolTipTextAt(1));
                    assertEquals("2", tabs.getTitleAt(1));
                    handlers.getLast().handle(mock(HotKeyEvent.class));
                    verify(notices.constructed().getFirst(), times(2)).show(any());
                    assertEquals(2, tabs.getTabCount() - 1);
                    Component second = tabs.getSelectedComponent();
                    Component listPanel = button(second, "Add").getParent().getParent();
                    assertEquals(0, first(listPanel, JList.class).getModel().getSize());
                    tabs.setSelectedIndex(0);
                    dialogs.when(() -> JOptionPane.showInputDialog(first, "Draft name", "")).thenReturn("Saved");
                    button(first, "Rename").doClick(0);
                    assertEquals("1 · Saved", tabs.getTitleAt(0));
                    field.setText("later");
                    field.postActionEvent();
                    assertEquals(List.of("alpha"), snapshot.get().payloadSets().getFirst().resolve());
                    button(first, "Close").doClick(0);
                    assertEquals(1, tabs.getTabCount() - 1);
                    assertSame(second, tabs.getSelectedComponent());
                    verify(result, never()).dispose();
                    assertEquals(List.of("alpha"), snapshot.get().payloadSets().getFirst().resolve());
                    button(second, "Close").doClick(0);
                    assertEquals("3", tabs.getTitleAt(0));
                    provider.shutdown();
                    verify(result).dispose();
                }
            }
        });
    }

    private JButton newDraftButton(JTabbedPane tabs) {
        JButton add = (JButton) tabs.getTabComponentAt(tabs.getTabCount() - 1);
        assertEquals("+", add.getText());
        return add;
    }

    @Test void closedNumbersAreNeverReused() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            setup();
            DraftWorkspace workspace = new DraftWorkspace(api, ignored -> {});
            JTabbedPane tabs = workspace.component();
            newDraftButton(tabs).doClick(0);
            newDraftButton(tabs).doClick(0);
            tabs.setSelectedIndex(1);
            button(tabs.getSelectedComponent(), "Close").doClick(0);
            assertEquals("1", tabs.getTitleAt(0));
            assertEquals("3", tabs.getTitleAt(1));
            newDraftButton(tabs).doClick(0);
            assertEquals("4", tabs.getTitleAt(tabs.getSelectedIndex()));
            workspace.receive(request("example.test", "/search"));
            assertEquals("1", tabs.getTitleAt(tabs.getSelectedIndex()));
            tabs.setSize(1000, 650);
            tabs.addNotify();
            tabs.validate();
            Rectangle header = tabs.getBoundsAt(0);
            MouseEvent hover = new MouseEvent(tabs, MouseEvent.MOUSE_MOVED, 0, 0,
                    header.x + header.width / 2, header.y + header.height / 2, 0, 0, 0, false, MouseEvent.NOBUTTON);
            try {
                assertEquals("GET http://example.test:80", tabs.getToolTipText(hover));
            } finally {
                tabs.removeNotify();
            }
        });
    }

    @Test void blankDraftsWithSettingsPayloadsOrNamesSurviveDelivery() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            setup();
            DraftWorkspace workspace = new DraftWorkspace(api, ignored -> {});
            JTabbedPane tabs = workspace.component();
            Component settings = tabs.getSelectedComponent();
            JSpinner spinner = children(settings).filter(JSpinner.class::isInstance).map(JSpinner.class::cast)
                    .filter(s -> Integer.valueOf(5).equals(s.getValue())).findFirst().orElseThrow();
            spinner.setValue(7);
            newDraftButton(tabs).doClick(0);
            Component payload = tabs.getSelectedComponent();
            first(button(payload, "Add").getParent(), JTextField.class).setText("unfinished");
            newDraftButton(tabs).doClick(0);
            Component renamed = tabs.getSelectedComponent();
            try (var dialogs = mockStatic(JOptionPane.class)) {
                dialogs.when(() -> JOptionPane.showInputDialog(renamed, "Draft name", "")).thenReturn("Later");
                button(renamed, "Rename").doClick(0);
                dialogs.when(() -> JOptionPane.showConfirmDialog(renamed, "Discard this draft?", "Close draft",
                        JOptionPane.OK_CANCEL_OPTION)).thenReturn(JOptionPane.CANCEL_OPTION);
                button(renamed, "Close").doClick(0);
            }
            workspace.receive(request("third.test", "/new"));
            assertEquals(4, tabs.getTabCount() - 1);
            assertEquals("3 · Later", tabs.getTitleAt(2));
            assertEquals(7, spinner.getValue());
            assertEquals("unfinished", first(button(payload, "Add").getParent(), JTextField.class).getText());
        });
    }
}
