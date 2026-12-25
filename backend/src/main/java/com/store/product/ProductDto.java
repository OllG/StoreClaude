package com.store.product;

import com.store.discount.DiscountInfo;
import java.math.BigDecimal;
import java.util.List;

/** Public product view. price = effective price (discounted when a discount is active). */
public record ProductDto(Long id, String name, String description, String imageUrl, List<String> categories,
                         BigDecimal regularPrice, BigDecimal price, DiscountInfo discount, int stock,
                         int lowStockThreshold, StockState stockState, ProductStatus status) {
}
