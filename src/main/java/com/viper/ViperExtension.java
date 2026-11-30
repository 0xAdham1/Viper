package com.viper;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.Registration;
import com.viper.ui.ViperContextMenuProvider;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

/**
 * Burp entry point for the Viper Intruder-style extension.
 *
 * <p>Registers the "Viper" suite tab and the "Send to Viper" context-menu item,
 * and tears both down on unload.
 */
public class ViperExtension implements BurpExtension {

    private final List<Registration> registrations = new ArrayList<>();

    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("Viper");

        // Build Swing UI on the EDT, then register it.
        ViperContextMenuProvider provider = createProviderOnEdt(api);

        registrations.add(
                api.userInterface().registerSuiteTab("Viper", provider.component()));
        registrations.add(
                api.userInterface().registerContextMenuItemsProvider(provider));

        // Clean up explicitly on unload (Burp also auto-deregisters, but we own
        // these registrations and the attack executor's threads).
        api.extension().registerUnloadingHandler(() -> {
            provider.shutdown();  // cancel any running attack, stop the pool
            for (Registration registration : registrations) {
                if (registration.isRegistered()) {
                    registration.deregister();
                }
            }
            registrations.clear();
            api.logging().logToOutput("Viper extension unloaded.");
        });

        api.logging().logToOutput("Viper extension loaded.");
    }

    private static ViperContextMenuProvider createProviderOnEdt(MontoyaApi api) {
        if (SwingUtilities.isEventDispatchThread()) {
            return new ViperContextMenuProvider(api);
        }
        final ViperContextMenuProvider[] holder = new ViperContextMenuProvider[1];
        try {
            SwingUtilities.invokeAndWait(() -> holder[0] = new ViperContextMenuProvider(api));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while building Viper UI", e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Failed to build Viper UI", e.getCause());
        }
        return holder[0];
    }
}
