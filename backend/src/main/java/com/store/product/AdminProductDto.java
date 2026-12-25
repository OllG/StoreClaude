package com.store.product;

import com.store.discount.DiscountInfo;
import java.math.BigDecimal;
import java.time.Instant;

public record AdminProductDto(Long id, String name, String description, String imageUrl, String category,
                              BigDecimal regularPrice, BigDecimal price, DiscountInfo discount, int stock,
                              int lowStockThreshold, StockState stockState, ProductStatus status,
                              BigDecimal costPrice, int soldCount, Instant createdAt) {
}
