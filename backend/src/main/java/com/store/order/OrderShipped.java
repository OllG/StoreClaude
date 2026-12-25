package com.store.order;

/** An order was marked as shipped. Published inside the order transaction. */
public record OrderShipped(String email, String orderNumber, String carrier, String trackingNumber) {
}
