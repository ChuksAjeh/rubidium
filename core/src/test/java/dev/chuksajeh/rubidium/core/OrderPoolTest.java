package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderPoolTest {

    @Test
    void acquireIsRefusedWhenEmptyAndReleasedSlotComesBack() {
        OrderPool pool = new OrderPool(3);
        assertEquals(3, pool.freeCount());
        assertEquals(2, pool.acquire());
        assertEquals(1, pool.acquire());
        assertEquals(0, pool.acquire());
        assertEquals(0, pool.freeCount());
        assertEquals(OrderPool.EMPTY, pool.acquire());

        pool.release(1);
        assertEquals(1, pool.freeCount());
        assertEquals(1, pool.acquire());
        assertEquals(OrderPool.EMPTY, pool.acquire());
    }

    @Test
    void releasedOrderIsTheSameObjectAndReadsEmpty() {
        OrderPool pool = new OrderPool(1);
        int slot = pool.acquire();
        Order order = pool.get(slot);
        order.orderQty = 100;
        order.accept();

        pool.release(slot);

        assertSame(order, pool.get(pool.acquire()));
        assertEquals(0, order.orderQty);
        assertEquals(OrderStatus.PENDING_NEW, order.status);
    }

    @Test
    void releaseThrowsWhenSlotIsNotInUse() {
        OrderPool pool = new OrderPool(2);
        int slot = pool.acquire();
        pool.release(slot);
        assertThrows(IllegalStateException.class, () -> pool.release(slot));
        assertEquals(2, pool.freeCount());
    }

    @Test
    void poolThrowsOnCapacityBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> new OrderPool(0));
    }
}
