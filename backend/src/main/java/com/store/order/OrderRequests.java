package com.store.order;

import com.store.common.AddressInput;
import com.store.common.ContactDto;
import com.store.user.ShipmentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** Request bodies of the order endpoints. Unknown JSON fields (such as a client-side price) are ignored. */
public final class OrderRequests {

    private OrderRequests() {
    }

    public record Item(@NotNull Long productId, @NotNull @Min(1) @Max(999) Integer quantity) {
    }

    public record Place(@NotEmpty @Size(max = 50) @Valid List<@NotNull Item> items, @NotNull @Valid ContactDto contact,
                        @NotNull ShipmentMethod shipmentMethod, String parcelLockerCode,
                        @Valid AddressInput address) {
    }

    public record Note(String note) {
    }

    public record StatusChange(@NotNull OrderStatus status, String note) {
    }

    public record Shipment(@NotBlank String carrier, @NotBlank String trackingNumber) {
    }

    public record ContactCorrection(@NotNull @Valid ContactDto contact, @Valid AddressInput address,
                                    String parcelLockerCode) {
    }

    public record Cancel(@NotBlank String reason) {
    }

    public record ReturnShipment(@NotBlank String returnTrackingNumber) {
    }

    public record ReturnItem(@NotNull Long orderItemId, @NotNull @Min(0) Integer restockQuantity) {
    }

    public record ReturnReceived(@Valid List<@NotNull ReturnItem> items, String note) {
    }

    public record Refund(@DecimalMin("0.01") BigDecimal amount, @NotBlank String reference) {
    }
}
