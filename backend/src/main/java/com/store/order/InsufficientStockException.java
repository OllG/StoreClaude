package com.store.order;

import com.store.common.ConflictException;

/** Rule 1: thrown when the atomic stock UPDATE changes 0 rows. Rolls back the order, HTTP 409. */
public class InsufficientStockException extends ConflictException {

    public InsufficientStockException(String productName, int available) {
        super("INSUFFICIENT_STOCK", "Only %d left of \"%s\"".formatted(Math.max(available, 0), productName));
    }
}
