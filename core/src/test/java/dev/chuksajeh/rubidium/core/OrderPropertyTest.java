package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.enums.OrderEvent;
import dev.chuksajeh.rubidium.model.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Random events, legal and illegal, on many orders. A failure prints the seed;
 * run it again with -Drubidium.seed=... to get the same events.
 */
class OrderPropertyTest {

    private static final int ORDERS = 50_000;
    private static final int EVENTS_PER_ORDER = 20;
    private static final OrderEvent[] EVENTS = OrderEvent.values();

    @Test
    void invariantsHoldAfterEveryRandomEvent() {
        long seed = Long.getLong("rubidium.seed", System.nanoTime());
        SplittableRandom random = new SplittableRandom(seed);
        Order order = new Order();
        for (int i = 0; i < ORDERS; i++) {
            order.reset();
            order.price = 1000200;
            order.orderQty = random.nextLong(1, 200);
            // most orders start accepted, or a random first event would usually leave them stuck
            if (random.nextInt(10) > 0) {
                order.accept();
            }
            for (int e = 0; e < EVENTS_PER_ORDER; e++) {
                step(order, EVENTS[random.nextInt(EVENTS.length)], random, "seed " + seed + ", order " + i + ", event " + e);
            }
        }
    }

    private static void step(Order order, OrderEvent event, SplittableRandom random, String where) {
        String at = where + ", " + event + " on " + describe(order);
        String before = describe(order);
        OrderStatus statusBefore = order.status;
        long cumBefore = order.cumQty;

        long result = apply(order, event, random);

        if (result < 0) {
            assertEquals(before, describe(order), at + ": a rejected event changed the order");
        } else {
            assertEquals(Transitions.LEGAL, Transitions.check(statusBefore, event), at);
        }
        assertTrue(order.cumQty >= cumBefore, at + ": CumQty went down");
        assertTrue(order.cumQty + order.leavesQty <= order.orderQty, at + ": " + describe(order));
        if (order.status.isTerminal()) {
            assertEquals(0, order.leavesQty, at);
        } else if (order.status != OrderStatus.PENDING_NEW) {
            assertEquals(order.orderQty, order.cumQty + order.leavesQty, at);
            assertTrue(order.leavesQty > 0, at);
        }
        if (order.status == OrderStatus.NEW) {
            assertEquals(0, order.cumQty, at);
        } else if (order.status == OrderStatus.PARTIALLY_FILLED) {
            assertTrue(order.cumQty > 0, at);
        } else if (order.status == OrderStatus.FILLED) {
            assertEquals(order.orderQty, order.cumQty, at);
        }
    }

    private static long apply(Order order, OrderEvent event, SplittableRandom random) {
        return switch (event) {
            case ACCEPT -> order.accept();
            case FILL -> order.fill(random.nextLong(1, Math.max(1, order.leavesQty) + 1), random.nextLong(1, 2_000_000));
            case CANCEL_REQ -> order.cancelRequest();
            case CANCEL_CONFIRM -> order.cancelConfirm();
            case REPLACE_REQ -> order.replaceRequest(random.nextLong(1, 2_000_000), random.nextLong(-1, 200));
            case REJECT -> order.reject();
            case EXPIRE -> order.expire();
        };
    }

    private static String describe(Order order) {
        return order.status + " qty " + order.orderQty + " cum " + order.cumQty + " leaves " + order.leavesQty
                + " price " + order.price + " traded " + order.tradedValue;
    }
}
