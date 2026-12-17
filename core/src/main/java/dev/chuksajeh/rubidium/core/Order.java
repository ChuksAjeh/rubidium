package dev.chuksajeh.rubidium.core;

import dev.chuksajeh.rubidium.model.enums.OrderStatus;

public final class Order {
    final byte[] clOrdId = new byte[32]; // allocated once
    int clOrdIdLen;
    long price;        // scaled
    long orderQty;
    long cumQty;
    long leavesQty;
    long tradedValue;  // Σ LastPx × LastQty
    OrderStatus status;

    void reset() {
        clOrdIdLen = 0;
        price = 0;
        orderQty = 0;
        cumQty=0;
        leavesQty=0;
        tradedValue=0;
        status=null;
    }
}