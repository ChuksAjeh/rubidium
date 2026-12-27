package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.Price;
import dev.chuksajeh.rubidium.model.Quantity;
import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import dev.chuksajeh.rubidium.model.enums.OrderEvent;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import dev.chuksajeh.rubidium.model.enums.Side;

/**
 * One order. Made once by the OrderPool and reused, so nothing here allocates after the constructor.
 * There is one method per event. Each returns Transitions.LEGAL (0), or a negative reject code, in which case
 * nothing on the order has changed. They only throw if our own state is broken.
 */
public final class Order {
    static final int MAX_CL_ORD_ID = 32;

    final byte[] clOrdId = new byte[MAX_CL_ORD_ID]; // allocated once
    int clOrdIdLen;
    final byte[] pendingClOrdId = new byte[MAX_CL_ORD_ID]; // ClOrdID of a cancel or replace waiting for the venue
    int pendingClOrdIdLen;
    long orderId;
    int accountId;
    int symbolId;
    Side side;
    long price;        // scaled
    long orderQty;
    long cumQty;
    long leavesQty;
    long tradedValue;  // Σ LastPx × LastQty
    OrderStatus status = OrderStatus.PENDING_NEW;

    void reset() {
        clOrdIdLen = 0;
        pendingClOrdIdLen = 0;
        orderId = 0;
        accountId = 0;
        symbolId = 0;
        side = null;
        price = 0;
        orderQty = 0;
        cumQty = 0;
        leavesQty = 0;
        tradedValue = 0;
        status = OrderStatus.PENDING_NEW;
    }

    /** Copies the ClOrdID (11) in, because the message buffer is reused. */
    long setClOrdId(byte[] src, int off, int len) {
        if (len < 1 || len > MAX_CL_ORD_ID) {
            return ErrorCode.CL_ORD_ID_LENGTH.value();
        }
        System.arraycopy(src, off, clOrdId, 0, len);
        clOrdIdLen = len;
        return Transitions.LEGAL;
    }

    /** Copies in the ClOrdID (11) of a cancel or replace request, which the venue answers later. */
    long setPendingClOrdId(byte[] src, int off, int len) {
        if (len < 1 || len > MAX_CL_ORD_ID) {
            return ErrorCode.CL_ORD_ID_LENGTH.value();
        }
        System.arraycopy(src, off, pendingClOrdId, 0, len);
        pendingClOrdIdLen = len;
        return Transitions.LEGAL;
    }

    long accept() {
        long result = Transitions.check(status, OrderEvent.ACCEPT);
        if (result < 0) {
            return result;
        }
        if (Quantity.check(orderQty) < 0) {
            throw new IllegalStateException("accepted an order with quantity " + orderQty);
        }
        status = OrderStatus.NEW;
        leavesQty = orderQty;
        return result;
    }

    long reject() {
        long result = Transitions.check(status, OrderEvent.REJECT);
        if (result < 0) {
            return result;
        }
        status = OrderStatus.REJECTED;
        return result;
    }

    long fill(long lastQty, long lastPx) {
        long result = Transitions.check(status, OrderEvent.FILL);
        if (result < 0) {
            return result;
        }
        if (lastQty < 1 || lastQty > leavesQty) {
            throw new IllegalStateException("fill of " + lastQty + " with " + leavesQty + " left on the order");
        }
        if (lastPx < 1 || lastPx > Price.BOUNDED_MAX) {
            throw new IllegalStateException("fill at price " + lastPx);
        }
        tradedValue = Math.addExact(tradedValue, Price.multiply(lastPx, lastQty));
        cumQty += lastQty;
        leavesQty -= lastQty;
        status = leavesQty == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
        return result;
    }

    /** Changes nothing: the order is live until the venue confirms the cancel, and can still fill. */
    long cancelRequest() {
        return Transitions.check(status, OrderEvent.CANCEL_REQ);
    }

    long cancelConfirm() {
        return finish(OrderEvent.CANCEL_CONFIRM, OrderStatus.CANCELED);
    }

    long expire() {
        return finish(OrderEvent.EXPIRE, OrderStatus.EXPIRED);
    }

    /** Does the whole change: there is no separate replace confirm until the venue is remote. */
    long replaceRequest(long newPrice, long newQty) {
        long result = Transitions.check(status, OrderEvent.REPLACE_REQ);
        if (result < 0) {
            return result;
        }
        long qty = Quantity.check(newQty);
        if (qty < 0) {
            return qty;
        }
        if (newQty < cumQty) {
            return ErrorCode.REPLACE_BELOW_CUM_QTY.value();
        }
        if (newPrice < 1 || newPrice > Price.BOUNDED_MAX) {
            throw new IllegalStateException("replace with price " + newPrice + ", which Price.parse never returns");
        }
        price = newPrice;
        orderQty = newQty;
        leavesQty = newQty - cumQty;
        if (leavesQty == 0) {
            status = OrderStatus.FILLED;
        }
        return result;
    }

    /** AvgPx (6), worked out only when a report is written. Rounded half-even, and 0 before the first fill. */
    long avgPx() {
        if (cumQty == 0) {
            return 0;
        }
        long avg = tradedValue / cumQty;
        long twiceRemainder = 2 * (tradedValue % cumQty);
        boolean roundUp = twiceRemainder > cumQty || (twiceRemainder == cumQty && avg % 2 != 0);
        return roundUp ? avg + 1 : avg;
    }

    /** Keeps CumQty, but nothing is left to execute. */
    private long finish(OrderEvent event, OrderStatus end) {
        long result = Transitions.check(status, event);
        if (result < 0) {
            return result;
        }
        status = end;
        leavesQty = 0;
        return result;
    }
}
