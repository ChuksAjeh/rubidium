package dev.chuksajeh.rubidium.model.enums;

import java.util.Arrays;

/**
 * FIX tag 54. Read from the client, so it has a decode table.
 */
public enum Side {
    BUY((byte) '1'),
    SELL((byte) '2'),
    /** Any character we do not support. It is never sent, so it has no wire character. */
    UNKNOWN((byte) 0);

    private static final Side[] BY_WIRE = new Side[128];

    static {
        Arrays.fill(BY_WIRE, UNKNOWN);
        for (Side constant : values()) {
            BY_WIRE[constant.wire] = constant;
        }
    }

    private final byte wire;

    Side(byte wire) {
        this.wire = wire;
    }

    /**
     * Turns the character read from tag 54 into its constant, or UNKNOWN if we do not support it.
     * An array read, so nothing is allocated. A byte above 127 is negative in Java, so it is checked first.
     */
    public static Side fromWire(byte b) {
        return b < 0 ? UNKNOWN : BY_WIRE[b];
    }

    /** The character for tag 54. */
    public byte wire() {
        return wire;
    }
}
