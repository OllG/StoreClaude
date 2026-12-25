package com.store.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class ProductRequests {

    private ProductRequests() {
    }

    public record Create(@NotBlank String name, String description, String imageUrl, @NotBlank String category,
                         @NotNull @DecimalMin("0.01") BigDecimal regularPrice,
                         @NotNull @DecimalMin("0.00") BigDecimal costPrice, @Min(0) int stock,
                         @Min(0) Integer lowStockThreshold) {
    }

    public record Update(@NotBlank String name, String description, String imageUrl, @NotBlank String category,
                         @NotNull @DecimalMin("0.01") BigDecimal regularPrice,
                         @NotNull @DecimalMin("0.00") BigDecimal costPrice, @Min(0) Integer lowStockThreshold) {
    }

    public record Status(@NotNull ProductStatus status) {
    }

    public record Price(@NotNull @DecimalMin("0.01") BigDecimal regularPrice) {
    }

    public record Restock(@Min(1) int quantity, String note) {
    }
}
