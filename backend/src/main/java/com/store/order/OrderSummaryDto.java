package com.store.order;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryDto(Long id, String orderNumber, OrderStatus status, OrderGroup group, Instant createdAt,
                              String customerName, String email, boolean guest, BigDecimal totalAmount,
                              int itemCount) {

    /** itemCount = sum of item quantities. Touches order.items (needs an open transaction). */
    public static OrderSummaryDto from(Order o) {
        return new OrderSummaryDto(o.getId(), o.getOrderNumber(), o.getStatus(), o.getStatus().group(),
                o.getCreatedAt(), o.contactFullName(), o.getContactEmail(), o.getUser() == null, o.getTotalAmount(),
                o.getItems().stream().mapToInt(OrderItem::getQuantity).sum());
    }
}
