package com.store.order;

import java.util.List;

public enum OrderStatus {
    AWAITING_PAYMENT, IN_REALIZATION, AWAITING_COURIER, SHIPPED, DELIVERED,
    CANCELLED_AWAITING_REFUND, CANCELLED,
    /** Return by the buyer: RETURN_CREATED, RETURN_IN_TRANSIT, RETURN_RECEIVED, REFUNDED. */
    RETURN_CREATED,
    /** Also used when staff cancel a shipped order. */
    RETURN_IN_TRANSIT,
    RETURN_RECEIVED, REFUNDED;

    /** Statuses of orders with any cancellation or return step; excluded from stats and popularity. */
    public static final List<OrderStatus> CANCELLATION_STATUSES =
            List.of(CANCELLED_AWAITING_REFUND, CANCELLED, RETURN_CREATED, RETURN_IN_TRANSIT, RETURN_RECEIVED, REFUNDED);

    public OrderGroup group() {
        return switch (this) {
            case DELIVERED, CANCELLED, REFUNDED -> OrderGroup.FINISHED;
            case RETURN_CREATED, RETURN_IN_TRANSIT, RETURN_RECEIVED, CANCELLED_AWAITING_REFUND -> OrderGroup.CANCELLING;
            default -> OrderGroup.ACTIVE;
        };
    }
}
