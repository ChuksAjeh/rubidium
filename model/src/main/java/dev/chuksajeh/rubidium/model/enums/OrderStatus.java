package dev.chuksajeh.rubidium.model.enums;

public enum OrderStatus {
    NEW, PARTIALLY_FILLED, FILLED, CANCELED, REJECTED, EXPIRED;

    public boolean isTerminal() {
        return this != NEW && this != PARTIALLY_FILLED;
    }
}