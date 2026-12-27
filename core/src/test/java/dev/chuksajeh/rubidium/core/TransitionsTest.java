package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import dev.chuksajeh.rubidium.model.enums.OrderEvent;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransitionsTest {

    private static final long OK = Transitions.LEGAL;
    private static final long EARLY = ErrorCode.ORDER_NOT_ACCEPTED_YET.value();
    private static final long LATE = ErrorCode.TOO_LATE_TO_CANCEL.value();
    private static final long VENUE = ErrorCode.VENUE_OUT_OF_STEP.value();

    // the grid in ADR 0009, written out by hand so that it does not copy a mistake from Transitions
    private static final OrderStatus[] ROWS = {
            OrderStatus.PENDING_NEW, OrderStatus.NEW, OrderStatus.PARTIALLY_FILLED,
            OrderStatus.FILLED, OrderStatus.CANCELED, OrderStatus.REJECTED, OrderStatus.EXPIRED};
    private static final OrderEvent[] COLUMNS = {
            OrderEvent.ACCEPT, OrderEvent.REJECT, OrderEvent.FILL, OrderEvent.CANCEL_REQ,
            OrderEvent.CANCEL_CONFIRM, OrderEvent.REPLACE_REQ, OrderEvent.EXPIRE};
    private static final long[][] GRID = {
            {OK, OK, VENUE, EARLY, VENUE, EARLY, VENUE},
            {VENUE, VENUE, OK, OK, OK, OK, OK},
            {VENUE, VENUE, OK, OK, OK, OK, OK},
            {VENUE, VENUE, VENUE, LATE, VENUE, LATE, VENUE},
            {VENUE, VENUE, VENUE, LATE, VENUE, LATE, VENUE},
            {VENUE, VENUE, VENUE, LATE, VENUE, LATE, VENUE},
            {VENUE, VENUE, VENUE, LATE, VENUE, LATE, VENUE}};

    @Test
    void everyCellMatchesTheGrid() {
        assertEquals(OrderStatus.values().length, ROWS.length);
        assertEquals(OrderEvent.values().length, COLUMNS.length);
        for (int r = 0; r < ROWS.length; r++) {
            for (int c = 0; c < COLUMNS.length; c++) {
                assertEquals(GRID[r][c], Transitions.check(ROWS[r], COLUMNS[c]), ROWS[r] + " + " + COLUMNS[c]);
            }
        }
    }
}
