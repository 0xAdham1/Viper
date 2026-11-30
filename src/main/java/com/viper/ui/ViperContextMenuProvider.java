package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.Registration;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.ui.contextmenu.*;
import burp.api.montoya.ui.hotkey.*;

import javax.swing.*;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.util.List;
import java.util.Optional;

/** Both entry points snapshot the source request and deliver it on the EDT. */
public final class ViperContextMenuProvider implements ContextMenuItemsProvider {
    private static final String PREFERENCE = "sendToViperShortcut";
    private final MontoyaApi api;
    private final DeliveryNotice notice = new DeliveryNotice();
    private final DraftWorkspace workspace;
    private Registration registration;
    private String binding;
    private volatile long generation;
    private volatile boolean closed;

    public ViperContextMenuProvider(MontoyaApi api) {
        this.api = api;
        workspace = new DraftWorkspace(api, this::changeShortcut);
        String saved = api.persistence().preferences().getString(PREFERENCE);
        try {
            register(saved == null ? "Ctrl+Alt+V" : saved);
        } catch (RuntimeException ex) {
            api.logging().logToError("Send to Viper shortcut unavailable: " + ex.getMessage());
        }
    }

    public Component component() { return workspace.component(); }

    private void register(String value) {
        long version = ++generation;
        registration = api.userInterface().registerHotKeyHandler(HotKey.hotKey("Send to Viper", value), event -> {
            if (version != generation || closed) return;
            deliver(requestFrom(event.invocationType(), event.messageEditorRequestResponse(),
                    event.selectedRequestResponses()));
        });
        if (!registration.isRegistered()) {
            registration = null;
            throw new IllegalStateException("Burp did not register " + value);
        }
        binding = value;
        workspace.showShortcut(value);
    }

    private void release() {
        generation++;
        if (registration != null && registration.isRegistered()) registration.deregister();
        registration = null;
        binding = null;
        workspace.showShortcut("Unassigned");
    }

    void changeShortcut(String value) {
        if (value.equalsIgnoreCase(binding)) return;
        String previous = binding;
        release();
        try {
            register(value);
        } catch (RuntimeException ex) {
            if (previous != null) {
                try { register(previous); }
                catch (RuntimeException restore) { api.logging().logToError(restore.toString()); }
            }
            JOptionPane.showMessageDialog(component(), ex.getMessage(), "Shortcut unavailable",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        api.persistence().preferences().setString(PREFERENCE, value);
    }

    public void shutdown() {
        closed = true;
        Runnable cleanup = () -> {
            release();
            notice.dispose();
            workspace.shutdown();
        };
        if (SwingUtilities.isEventDispatchThread()) cleanup.run();
        else SwingUtilities.invokeLater(cleanup);
    }

    @Override
    public List<Component> provideMenuItems(ContextMenuEvent event) {
        Optional<HttpRequest> request = requestFrom(event.invocationType(),
                event.messageEditorRequestResponse(), event.selectedRequestResponses());
        if (request.isEmpty()) return List.of();
        JMenuItem item = new JMenuItem("Send to Viper");
        item.addActionListener(e -> deliver(request));
        return List.of(item);
    }

    static Optional<HttpRequest> requestFrom(InvocationType type,
            Optional<MessageEditorHttpRequestResponse> editor, List<HttpRequestResponse> rows) {
        Optional<HttpRequest> request;
        if (type != InvocationType.PROXY_HISTORY && editor.isPresent()) {
            request = editor.map(MessageEditorHttpRequestResponse::requestResponse).map(HttpRequestResponse::request);
        } else {
            request = rows.stream().findFirst().map(HttpRequestResponse::request);
        }
        return request.filter(r -> r.httpService() != null && r.method() != null && !r.method().isBlank());
    }

    private void deliver(Optional<HttpRequest> request) {
        if (request.isEmpty()) return;
        Runnable receive = () -> {
            if (closed) return;
            Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
            workspace.receive(request.get());
            if (owner == null) owner = api.userInterface().swingUtils().suiteFrame();
            notice.show(owner);
        };
        if (SwingUtilities.isEventDispatchThread()) receive.run();
        else SwingUtilities.invokeLater(receive);
    }
}
