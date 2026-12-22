package dev.chuksajeh.rubidium.model.enums;

public enum ErrorCode {
    EMPTY(-1L, 99, "Price is empty"),
    JUNK(-2L, 99, "Price contains invalid characters"),
    NEGATIVE_OR_ZERO(-3L, 99, "Price must be greater than zero"),
    TOO_MANY_DECIMALS(-4L, 99, "Price has more than 4 decimal places"),
    OVER_BOUND(-5L, 99, "Price is above the maximum allowed");

    private final long value;
    private final int ordRejReason;
    private final String text;

    ErrorCode(long value, int ordRejReason, String text) {
        this.value = value;
        this.ordRejReason = ordRejReason;
        this.text = text;
    }

    /** FIX tag 103 (OrdRejReason) for the 35=8 reject. */
    public int ordRejReason() {
        return ordRejReason;
    }

    /** FIX tag 58 (Text) for the 35=8 reject. */
    public String text() {
        return text;
    }

    public long getValue() {
        return value;
    }
}

