package dev.chuksajeh.rubidium.model.enums;

import java.util.Arrays;

/**
 * FIX tag 40. MARKET is known so that it can be rejected by name; only LIMIT is accepted.
 */
public enum OrderType {
    MARKET((byte) '1'),
    LIMIT((byte) '2'),
    /** Any character we do not support. It is never sent, so it has no wire character. */
    UNKNOWN((byte) 0);

    private static final OrderType[] BY_WIRE = new OrderType[128];

    static {
        Arrays.fill(BY_WIRE, UNKNOWN);
        for (OrderType constant : values()) {
            BY_WIRE[constant.wire] = constant;
        }
    }

    private final byte wire;

    OrderType(byte wire) {
        this.wire = wire;
    }

    /**
     * Turns the character read from tag 40 into its constant, or UNKNOWN if we do not support it.
     * An array read, so nothing is allocated. A byte above 127 is negative in Java, so it is checked first.
     */
    public static OrderType fromWire(byte b) {
        return b < 0 ? UNKNOWN : BY_WIRE[b];
    }

    /** The character for tag 40. */
    public byte wire() {
        return wire;
    }
}
