package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.Price;
import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import dev.chuksajeh.rubidium.model.enums.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderTest {

    private static final long PRICE = 1000200; // 100.02

    @Test
    void acceptMakesOrderNew() {
        Order order = accepted(100);
        assertOrder(order, OrderStatus.NEW, 0, 100);
    }

    @Test
    void acceptThrowsWhenQuantityWasNeverChecked() {
        Order order = new Order();
        assertThrows(IllegalStateException.class, order::accept);
    }

    @Test
    void rejectOnEntryLeavesQuantitiesAtZero() {
        Order order = new Order();
        order.orderQty = 100;
        assertEquals(Transitions.LEGAL, order.reject());
        assertOrder(order, OrderStatus.REJECTED, 0, 0);
        assertEquals(0, order.avgPx());
    }

    @Test
    void fillIsPartialUntilNothingIsLeft() {
        Order order = accepted(100);
        assertEquals(Transitions.LEGAL, order.fill(60, PRICE));
        assertOrder(order, OrderStatus.PARTIALLY_FILLED, 60, 40);
        assertEquals(Transitions.LEGAL, order.fill(40, PRICE));
        assertOrder(order, OrderStatus.FILLED, 100, 0);
    }

    @Test
    void cancelRequestAfterLastFillIsTooLate() {
        Order order = accepted(100);
        order.fill(100, PRICE);
        assertEquals(ErrorCode.TOO_LATE_TO_CANCEL.value(), order.cancelRequest());
        assertOrder(order, OrderStatus.FILLED, 100, 0);
    }

    @Test
    void fillBetweenCancelRequestAndConfirmIsKept() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        assertEquals(Transitions.LEGAL, order.cancelRequest());
        assertOrder(order, OrderStatus.PARTIALLY_FILLED, 60, 40);
        order.fill(20, PRICE);
        assertEquals(Transitions.LEGAL, order.cancelConfirm());
        assertOrder(order, OrderStatus.CANCELED, 80, 0);
    }

    @Test
    void fillAfterCancelConfirmIsOutOfStep() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        order.cancelConfirm();
        assertEquals(ErrorCode.VENUE_OUT_OF_STEP.value(), order.fill(20, PRICE));
        assertOrder(order, OrderStatus.CANCELED, 60, 0);
    }

    @Test
    void expireKeepsWhatWasFilled() {
        Order order = accepted(100);
        order.fill(30, PRICE);
        assertEquals(Transitions.LEGAL, order.expire());
        assertOrder(order, OrderStatus.EXPIRED, 30, 0);
    }

    @Test
    void replaceBelowCumQtyIsRejected() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        assertEquals(ErrorCode.REPLACE_BELOW_CUM_QTY.value(), order.replaceRequest(PRICE + 100, 50));
        assertOrder(order, OrderStatus.PARTIALLY_FILLED, 60, 40);
        assertEquals(100, order.orderQty);
        assertEquals(PRICE, order.price);
    }

    @Test
    void replaceToCumQtyMakesOrderFilled() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        assertEquals(Transitions.LEGAL, order.replaceRequest(PRICE, 60));
        assertOrder(order, OrderStatus.FILLED, 60, 0);
    }

    @Test
    void replaceAboveCumQtyChangesPriceAndLeavesQty() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        assertEquals(Transitions.LEGAL, order.replaceRequest(PRICE + 100, 80));
        assertOrder(order, OrderStatus.PARTIALLY_FILLED, 60, 20);
        assertEquals(PRICE + 100, order.price);
    }

    @Test
    void replaceToZeroIsRejectedNotFilled() {
        // CumQty is 0 here, so without a quantity check this would count as "equal to CumQty"
        Order order = accepted(100);
        assertEquals(ErrorCode.QTY_OUT_OF_RANGE.value(), order.replaceRequest(PRICE, 0));
        assertOrder(order, OrderStatus.NEW, 0, 100);
    }

    @Test
    void fillAboveLeavesQtyThrowsAndChangesNothing() {
        Order order = accepted(100);
        order.fill(60, PRICE);
        assertThrows(IllegalStateException.class, () -> order.fill(41, PRICE));
        assertOrder(order, OrderStatus.PARTIALLY_FILLED, 60, 40);
        assertEquals(60 * PRICE, order.tradedValue);
    }

    @Test
    void avgPxRoundsHalfEven() {
        Order up = accepted(2);
        up.fill(1, 1000001);
        up.fill(1, 1000002);
        assertEquals(1000002, up.avgPx()); // 1000001.5 goes to the even 1000002

        Order down = accepted(2);
        down.fill(1, 1000002);
        down.fill(1, 1000003);
        assertEquals(1000002, down.avgPx()); // 1000002.5 also goes to the even 1000002
    }

    @Test
    void avgPxIsZeroBeforeFirstFill() {
        assertEquals(0, accepted(100).avgPx());
    }

    @Test
    void largestOrderFillsWithoutOverflow() {
        Order order = accepted(1_000_000_000);
        order.fill(999_999_999, Price.BOUNDED_MAX);
        order.fill(1, Price.BOUNDED_MAX);
        assertEquals(Price.BOUNDED_MAX, order.avgPx());
    }

    @Test
    void clOrdIdIsCopiedNotShared() {
        byte[] message = "11=ORD-001|".getBytes();
        Order order = new Order();
        assertEquals(Transitions.LEGAL, order.setClOrdId(message, 3, 7));
        message[3] = 'X';
        assertEquals("ORD-001", new String(order.clOrdId, 0, order.clOrdIdLen));
    }

    @Test
    void clOrdIdOutsideLengthIsRejected() {
        Order order = new Order();
        assertEquals(ErrorCode.CL_ORD_ID_LENGTH.value(), order.setClOrdId(new byte[33], 0, 33));
        assertEquals(ErrorCode.CL_ORD_ID_LENGTH.value(), order.setClOrdId(new byte[33], 0, 0));
        assertEquals(ErrorCode.CL_ORD_ID_LENGTH.value(), order.setPendingClOrdId(new byte[33], 0, 33));
        assertEquals(Transitions.LEGAL, order.setPendingClOrdId(new byte[33], 0, 32));
    }

    @Test
    void resetClearsEveryFieldAndKeepsTheArrays() {
        Order order = accepted(100);
        byte[] clOrdId = order.clOrdId;
        order.setClOrdId("ORD-001".getBytes(), 0, 7);
        order.setPendingClOrdId("ORD-002".getBytes(), 0, 7);
        order.orderId = 1;
        order.accountId = 2;
        order.symbolId = 3;
        order.side = Side.BUY;
        order.fill(60, PRICE);

        order.reset();

        assertEquals(0, order.clOrdIdLen);
        assertEquals(0, order.pendingClOrdIdLen);
        assertArrayEquals(new long[8], new long[]{order.orderId, order.accountId, order.symbolId, order.price,
                order.orderQty, order.cumQty, order.leavesQty, order.tradedValue});
        assertNull(order.side);
        assertEquals(OrderStatus.PENDING_NEW, order.status);
        assertSame(clOrdId, order.clOrdId);
    }

    private static Order accepted(long qty) {
        Order order = new Order();
        order.price = PRICE;
        order.orderQty = qty;
        assertEquals(Transitions.LEGAL, order.accept());
        return order;
    }

    private static void assertOrder(Order order, OrderStatus status, long cumQty, long leavesQty) {
        assertEquals(status, order.status);
        assertEquals(cumQty, order.cumQty);
        assertEquals(leavesQty, order.leavesQty);
    }
}
