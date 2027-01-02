package com.manvi.paymentservice.model;

public enum PaymentStatus {
    CREATED, PENDING, PAID, EXPIRED, PARTIALLY_REFUNDED, REFUNDED, CANCELLED, FAILED;

    public boolean canMoveTo(PaymentStatus next) {
        return switch (this) {
            case CREATED -> next == PENDING || next == FAILED;
            case PENDING -> next == PAID || next == EXPIRED || next == CANCELLED;
            // default -> false; // PAID, EXPIRED, CANCELLED and FAILED were final before refubd
            case PAID -> next == PARTIALLY_REFUNDED || next == REFUNDED;
            case PARTIALLY_REFUNDED -> next == REFUNDED;
            default -> false; // REFUNDED, EXPIRED, CANCELLED and FAILED are final
        };
    }
}
