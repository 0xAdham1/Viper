package com.viper.engine;

import java.util.List;

/**
 * The full description of an attack: the base request, the insertion points,
 * the payload sets, and the mode that ties them together.
 *
 * <p>Payload-set semantics depend on {@link #mode()}:
 * <ul>
 *   <li>{@code SNIPER} / {@code BATTERING_RAM} — a single payload set (index 0)
 *       is used for every position.</li>
 *   <li>{@code PITCHFORK} / {@code CLUSTER_BOMB} — payload set {@code i} feeds
 *       position {@code i}; the lists must be parallel.</li>
 * </ul>
 */
public final class AttackConfig {

    private final String baseRequest;
    private final List<PayloadPosition> positions;
    private final List<PayloadSet> payloadSets;
    private final AttackMode mode;

    public AttackConfig(String baseRequest,
                        List<PayloadPosition> positions,
                        List<PayloadSet> payloadSets,
                        AttackMode mode) {
        this.baseRequest = baseRequest;
        this.positions = List.copyOf(positions);
        this.payloadSets = List.copyOf(payloadSets);
        this.mode = mode;
    }

    public String baseRequest() {
        return baseRequest;
    }

    public List<PayloadPosition> positions() {
        return positions;
    }

    public List<PayloadSet> payloadSets() {
        return payloadSets;
    }

    public AttackMode mode() {
        return mode;
    }
}
