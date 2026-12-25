package com.store.order;

import java.util.List;

public enum OrderStatus {
    AWAITING_PAYMENT, IN_REALIZATION, AWAITING_COURIER, SHIPPED, DELIVERED,
    CANCELLED_AWAITING_REFUND, RETURN_IN_TRANSIT, CANCELLED;

    /** Statuses of orders with any cancellation step; excluded from stats and popularity. */
    public static final List<OrderStatus> CANCELLATION_STATUSES =
            List.of(CANCELLED_AWAITING_REFUND, RETURN_IN_TRANSIT, CANCELLED);

    public OrderGroup group() {
        return switch (this) {
            case DELIVERED, CANCELLED -> OrderGroup.FINISHED;
            case RETURN_IN_TRANSIT, CANCELLED_AWAITING_REFUND -> OrderGroup.CANCELLING;
            default -> OrderGroup.ACTIVE;
        };
    }
}
