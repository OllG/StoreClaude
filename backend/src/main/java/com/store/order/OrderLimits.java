package com.store.order;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Limits on unpaid orders, which hold stock, and on email addresses per IP. An admin can change them. Per email and per IP count guest orders;
 * per user counts the orders of an account. Reserved pieces per user count one account; per IP count all orders.
 */
public record OrderLimits(@NotNull @Min(1) @Max(100_000) Integer maxUnpaidPerEmail,
                          @NotNull @Min(1) @Max(100_000) Integer maxUnpaidPerUser,
                          @NotNull @Min(1) @Max(100_000) Integer maxUnpaidPerIp,
                          @NotNull @Min(1) @Max(100_000) Integer maxReservedPiecesPerIp,
                          @NotNull @Min(1) @Max(100_000) Integer maxReservedPiecesPerUser,
                          @NotNull @Min(1) @Max(100_000) Integer maxEmailsPerIp) {
}
