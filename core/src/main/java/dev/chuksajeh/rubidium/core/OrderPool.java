package dev.chuksajeh.rubidium.core;

/**
 * Every Order is made here at start-up and reused, so the core thread allocates nothing per order.
 * Only the core thread uses it, so there are no locks.
 * free is a stack of free slot numbers. top points at the top entry, so it is -1 when no slot is free.
 */
public final class OrderPool {
    /** Returned by acquire when every slot is in use. */
    public static final int EMPTY = -1;

    private final Order[] orders;
    private final int[] free;  // stack of free indexes
    private final boolean[] inUse; // only to catch a double release
    private int top;

    public OrderPool(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        orders = new Order[capacity];
        free = new int[capacity];
        inUse = new boolean[capacity];
        for (int i = 0; i < capacity; i++) {
            orders[i] = new Order();
            free[i] = i;
        }
        top = capacity - 1;
    }

    /** Returns a free slot, or EMPTY (-1). The order in it is always reset. */
    public int acquire() {
        if (top == -1) {
            return EMPTY;
        }
        int idx = free[top--];
        inUse[idx] = true;
        return idx;
    }

    /**
     * Resets the order and gives its slot back. Releasing a slot twice would hand one Order to two live orders,
     * so it throws.
     */
    public void release(int idx) {
        if (!inUse[idx]) {
            throw new IllegalStateException("slot " + idx + " is not in use");
        }
        inUse[idx] = false;
        orders[idx].reset();
        free[++top] = idx;
    }

    public Order get(int idx) {
        return orders[idx];
    }

    public int freeCount() {
        return top + 1;
    }
}
