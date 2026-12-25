package com.store.order;

import java.math.BigDecimal;

public record OrderItemDto(Long id, Long productId, String productName, int quantity, BigDecimal unitPrice,
                           BigDecimal lineTotal, int returnedQuantity, int restockedQuantity) {

    public static OrderItemDto from(OrderItem i) {
        return new OrderItemDto(i.getId(), i.getProduct().getId(), i.getProductName(), i.getQuantity(),
                i.getUnitPrice(), i.lineTotal(), i.getReturnedQuantity(), i.getRestockedQuantity());
    }
}
