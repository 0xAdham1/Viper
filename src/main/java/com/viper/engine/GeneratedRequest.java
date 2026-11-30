package com.viper.engine;

import java.util.List;

/**
 * One fully-realised request produced for an attack: the final request text plus
 * the payload value(s) that were spliced into it (one per varied position, in
 * position order). The payloads are carried alongside so the results table can
 * show which payload produced each response.
 */
public record GeneratedRequest(List<String> payloads, String request) {

    public GeneratedRequest {
        payloads = List.copyOf(payloads);
    }
}
