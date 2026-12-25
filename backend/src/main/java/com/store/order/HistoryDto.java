package com.store.order;

import java.time.Instant;

public record HistoryDto(OrderStatus status, Instant changedAt, String changedBy, String note) {

    /** showActor=false hides the staff name and the internal note (public tracking and the customer's own view). */
    public static HistoryDto from(OrderStatusHistory h, boolean showActor) {
        String by = showActor && h.getChangedBy() != null ? h.getChangedBy().fullName() : null;
        return new HistoryDto(h.getStatus(), h.getChangedAt(), by, showActor ? h.getNote() : null);
    }
}
