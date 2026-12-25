package com.store.discount;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public record DiscountRequest(@NotNull Long productId, @NotNull DiscountType type,
                              @NotNull @Digits(integer = 10, fraction = 2) BigDecimal value,
                              @NotNull Instant startsAt, @NotNull Instant endsAt) {
}
