package com.store.discount;

import java.math.BigDecimal;
import java.time.Instant;

public record DiscountInfo(Long id, DiscountType type, BigDecimal value, Instant endsAt) {

    public static DiscountInfo from(Discount d) {
        return new DiscountInfo(d.getId(), d.getType(), d.getValue(), d.getEndsAt());
    }
}
