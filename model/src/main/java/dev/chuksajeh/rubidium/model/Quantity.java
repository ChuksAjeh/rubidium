package dev.chuksajeh.rubidium.model;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;

/**
 * Quantities are whole numbers, so a plain long. This only holds the bound.
 */
public final class Quantity {
    /** With Price.BOUNDED_MAX this keeps price x quantity at or below 10^18, inside a long. */
    public static final long MAX = 1_000_000_000L;

    private Quantity() {
    }

    /**
     * Returns the quantity, or a negative reject code if it is outside 1 to MAX.
     */
    public static long check(long qty) {
        return qty < 1 || qty > MAX ? ErrorCode.QTY_OUT_OF_RANGE.value() : qty;
    }
}
