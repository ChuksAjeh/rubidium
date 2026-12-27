package dev.chuksajeh.rubidium.model.enums;

/**
 * FIX tag 150: what just happened to the order. Only sent, never read, so there is no decode table.
 */
public enum ExecType {
    NEW((byte) '0'),
    CANCELED((byte) '4'),
    REPLACED((byte) '5'),
    REJECTED((byte) '8'),
    EXPIRED((byte) 'C'),
    TRADE((byte) 'F');

    private final byte wire;

    ExecType(byte wire) {
        this.wire = wire;
    }

    /** The character for tag 150. */
    public byte wire() {
        return wire;
    }
}
