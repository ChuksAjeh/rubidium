package dev.chuksajeh.rubidium.model.enums;

/**
 * FIX tag 39: where the order stands now. Only sent, never read, so there is no decode table.
 */
public enum OrderStatus {
    /** Waiting for the venue to accept or reject the order. Internal for now. */
    PENDING_NEW((byte) 'A'),
    NEW((byte) '0'),
    PARTIALLY_FILLED((byte) '1'),
    FILLED((byte) '2'),
    CANCELED((byte) '4'),
    REJECTED((byte) '8'),
    EXPIRED((byte) 'C');

    private final byte wire;

    OrderStatus(byte wire) {
        this.wire = wire;
    }

    /** The character for tag 39. */
    public byte wire() {
        return wire;
    }

    public boolean isTerminal() {
        return this != PENDING_NEW && this != NEW && this != PARTIALLY_FILLED;
    }
}
