package dev.chuksajeh.rubidium.model.enums;

import java.util.Arrays;

/**
 * FIX tag 59. Read from the client. If the tag is absent the order is DAY, which is for the caller to apply.
 */
public enum TimeInForce {
    DAY((byte) '0'),
    IOC((byte) '3'),
    /** Any character we do not support. It is never sent, so it has no wire character. */
    UNKNOWN((byte) 0);

    private static final TimeInForce[] BY_WIRE = new TimeInForce[128];

    static {
        Arrays.fill(BY_WIRE, UNKNOWN);
        for (TimeInForce constant : values()) {
            BY_WIRE[constant.wire] = constant;
        }
    }

    private final byte wire;

    TimeInForce(byte wire) {
        this.wire = wire;
    }

    /**
     * Turns the character read from tag 59 into its constant, or UNKNOWN if we do not support it.
     * An array read, so nothing is allocated. A byte above 127 is negative in Java, so it is checked first.
     */
    public static TimeInForce fromWire(byte b) {
        return b < 0 ? UNKNOWN : BY_WIRE[b];
    }

    /** The character for tag 59. */
    public byte wire() {
        return wire;
    }
}
