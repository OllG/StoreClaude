package com.store.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public final class ProductRequests {

    /** Blank means no image. Only https, so a stored URL can never be a script or plain-http address. */
    private static final String HTTPS_OR_EMPTY = "^\\s*(https://\\S+)?\\s*$";

    private ProductRequests() {
    }

    public record Create(@NotBlank @Size(max = 200) String name, @Size(max = 4000) String description,
                         @Size(max = 500) @Pattern(regexp = HTTPS_OR_EMPTY, message = "must start with https://") String imageUrl,
                         @NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 100) String> categories,
                         @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal regularPrice,
                         @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal costPrice, @Min(0) int stock,
                         @Min(0) Integer lowStockThreshold) {
    }

    public record Update(@NotBlank @Size(max = 200) String name, @Size(max = 4000) String description,
                         @Size(max = 500) @Pattern(regexp = HTTPS_OR_EMPTY, message = "must start with https://") String imageUrl,
                         @NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 100) String> categories,
                         @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal regularPrice,
                         @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal costPrice, @Min(0) Integer lowStockThreshold) {
    }

    public record Status(@NotNull ProductStatus status) {
    }

    public record Price(@NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal regularPrice) {
    }

    public record Restock(@Min(1) int quantity, @Size(max = 1000) String note) {
    }
}
