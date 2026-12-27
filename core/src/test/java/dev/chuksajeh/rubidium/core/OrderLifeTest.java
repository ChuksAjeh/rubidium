package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.Price;
import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The lifecycle of one order, from the price text to giving the slot back. */
class OrderLifeTest {

    @Test
    void orderIsParsedFilledAndReleased() {
        byte[] buf = "100.02".getBytes();
        long price = Price.parse(buf, 0, buf.length);
        assertEquals(1000200, price);

        OrderPool pool = new OrderPool(2);
        int slot = pool.acquire();
        Order order = pool.get(slot);
        order.price = price;
        order.orderQty = 100;

        assertEquals(Transitions.LEGAL, order.accept());
        assertEquals(Transitions.LEGAL, order.fill(30, price));
        assertEquals(OrderStatus.PARTIALLY_FILLED, order.status);
        assertEquals(Transitions.LEGAL, order.fill(70, price));
        assertEquals(ErrorCode.TOO_LATE_TO_CANCEL.value(), order.cancelRequest());

        assertEquals(OrderStatus.FILLED, order.status);
        assertEquals(order.orderQty, order.cumQty);
        assertEquals(0, order.leavesQty);
        byte[] out = new byte[11];
        assertEquals("100.02", new String(out, 0, Price.format(order.avgPx(), out, 0)));

        pool.release(slot);
        assertEquals(2, pool.freeCount());
    }
}
