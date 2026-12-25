package com.store.discount;

import java.math.BigDecimal;
import java.time.Instant;

public record DiscountDto(Long id, Long productId, String productName, DiscountType type, BigDecimal value,
                          Instant startsAt, Instant endsAt, String createdBy, boolean active) {

    public static DiscountDto from(Discount d, Instant now) {
        return new DiscountDto(d.getId(), d.getProduct().getId(), d.getProduct().getName(), d.getType(), d.getValue(),
                d.getStartsAt(), d.getEndsAt(), d.getCreatedBy() == null ? null : d.getCreatedBy().fullName(),
                d.isActiveAt(now));
    }
}
