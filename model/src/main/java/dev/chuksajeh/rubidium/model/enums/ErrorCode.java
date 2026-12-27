package dev.chuksajeh.rubidium.model.enums;

public enum ErrorCode {
    EMPTY(-1L, 99, 99, "Price is empty"),
    JUNK(-2L, 99, 99, "Price contains invalid characters"),
    NEGATIVE_OR_ZERO(-3L, 99, 99, "Price must be greater than zero"),
    TOO_MANY_DECIMALS(-4L, 99, 99, "Price has more than 4 decimal places"),
    OVER_BOUND(-5L, 99, 99, "Price is above the maximum allowed"),
    TOO_LATE_TO_CANCEL(-6L, -1, 0, "Order is already filled, cancelled, rejected or expired"),
    REPLACE_BELOW_CUM_QTY(-7L, -1, 99, "New quantity is below the quantity already filled"),
    ORDER_NOT_ACCEPTED_YET(-8L, -1, 99, "Order has not been accepted yet"),
    /** The venue sent an event that does not fit our state. Raise an alert; it is never sent to the client. */
    VENUE_OUT_OF_STEP(-9L, -1, -1, "Venue event does not match the order's state"),
    QTY_OUT_OF_RANGE(-10L, 13, 99, "Quantity must be between 1 and 1000000000"),
    CL_ORD_ID_LENGTH(-11L, 99, 99, "ClOrdID is empty or too long");

    private static final ErrorCode[] BY_CODE = new ErrorCode[values().length + 1];

    static {
        for (ErrorCode code : values()) {
            if (code.value != -(code.ordinal() + 1)) {
                throw new IllegalStateException(code + " has value " + code.value + ", expected " + -(code.ordinal() + 1));
            }
            BY_CODE[(int) -code.value] = code;
        }
    }

    private final long value;
    private final int ordRejReason;
    private final int cxlRejReason;
    private final String text;

    ErrorCode(long value, int ordRejReason, int cxlRejReason, String text) {
        this.value = value;
        this.ordRejReason = ordRejReason;
        this.cxlRejReason = cxlRejReason;
        this.text = text;
    }

    /**
     * Turns a reject code (e.g. -3) back into its constant.
     * An array read, so nothing is allocated. Anything that is not a known code is a bug and throws.
     */
    public static ErrorCode fromValue(long value) {
        if (value >= 0 || value < -(BY_CODE.length - 1)) {
            throw new IllegalArgumentException("Not a reject code: " + value);
        }
        return BY_CODE[(int) -value];
    }

    /** FIX tag 103 (OrdRejReason) for the 35=8 reject, or -1 if this code never rejects a new order. */
    public int ordRejReason() {
        return ordRejReason;
    }

    /** FIX tag 102 (CxlRejReason) for the 35=9 reject, or -1 if unused. A replace carries a price, so price codes have one. */
    public int cxlRejReason() {
        return cxlRejReason;
    }

    /** FIX tag 58 (Text) for the reject. */
    public String text() {
        return text;
    }

    public long value() {
        return value;
    }
}
