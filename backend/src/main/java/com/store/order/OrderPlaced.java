package com.store.order;

/** A customer placed an order on the site. Published inside the order transaction. */
public record OrderPlaced(String email, OrderDto order) {
}
