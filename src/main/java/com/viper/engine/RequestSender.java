package com.viper.engine;

import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;

/**
 * The single point where a request is actually dispatched. Isolating dispatch
 * behind this interface lets a future high-speed engine be swapped in as an
 * alternate mode without touching the executor, results model, or UI.
 */
public interface RequestSender {

    /**
     * Send one request and return its request/response pair. Called off the EDT,
     * from the attack executor's worker threads.
     */
    HttpRequestResponse send(HttpRequest request);
}
