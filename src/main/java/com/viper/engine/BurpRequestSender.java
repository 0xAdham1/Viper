package com.viper.engine;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.Http;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;

/**
 * Default {@link RequestSender} backed by Burp's own HTTP stack
 * ({@code api.http().sendRequest(...)}). This is the only path requests take —
 * never {@code java.net}.
 */
public final class BurpRequestSender implements RequestSender {

    private final Http http;

    public BurpRequestSender(MontoyaApi api) {
        this.http = api.http();
    }

    @Override
    public HttpRequestResponse send(HttpRequest request) {
        // Preserve the existing Burp transport. Redirect/timeout behavior must
        // be checked in the supported Burp version; Java-client tests cannot prove it.
        return http.sendRequest(request);
    }
}
