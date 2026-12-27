package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import dev.chuksajeh.rubidium.model.enums.OrderEvent;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;

import java.util.Arrays;

/**
 * The rulebook: which events are legal in which state (the grid in ADR 0009).
 * It only says legal or reject. The new status can depend on quantities (a fill can be partial or final),
 * so the event methods on Order work that out.
 */
public final class Transitions {
    public static final long LEGAL = 0;

    // [status.ordinal()][event.ordinal()] -> LEGAL, or a negative reject code
    private static final long[][] TABLE = build();

    private Transitions() {
    }

    /**
     * Returns LEGAL (0), or a negative reject code.
     */
    public static long check(OrderStatus status, OrderEvent event) {
        return TABLE[status.ordinal()][event.ordinal()];
    }

    private static long[][] build() {
        long[][] table = new long[OrderStatus.values().length][OrderEvent.values().length];

        // Anything not opened up below is the venue telling us something that does not fit our state.
        for (long[] row : table) {
            Arrays.fill(row, ErrorCode.VENUE_OUT_OF_STEP.value());
        }

        set(table, OrderStatus.PENDING_NEW, OrderEvent.ACCEPT, LEGAL);
        set(table, OrderStatus.PENDING_NEW, OrderEvent.REJECT, LEGAL);
        set(table, OrderStatus.PENDING_NEW, OrderEvent.CANCEL_REQ, ErrorCode.ORDER_NOT_ACCEPTED_YET.value());
        set(table, OrderStatus.PENDING_NEW, OrderEvent.REPLACE_REQ, ErrorCode.ORDER_NOT_ACCEPTED_YET.value());

        for (OrderStatus status : OrderStatus.values()) {
            if (status.isTerminal()) {
                set(table, status, OrderEvent.CANCEL_REQ, ErrorCode.TOO_LATE_TO_CANCEL.value());
                set(table, status, OrderEvent.REPLACE_REQ, ErrorCode.TOO_LATE_TO_CANCEL.value());
            } else if (status != OrderStatus.PENDING_NEW) {
                set(table, status, OrderEvent.FILL, LEGAL);
                set(table, status, OrderEvent.CANCEL_REQ, LEGAL);
                set(table, status, OrderEvent.CANCEL_CONFIRM, LEGAL);
                set(table, status, OrderEvent.REPLACE_REQ, LEGAL);
                set(table, status, OrderEvent.EXPIRE, LEGAL);
            }
        }
        return table;
    }

    private static void set(long[][] table, OrderStatus status, OrderEvent event, long result) {
        table[status.ordinal()][event.ordinal()] = result;
    }
}
