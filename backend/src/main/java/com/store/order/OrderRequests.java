package com.store.order;

import com.store.common.AddressInput;
import com.store.common.ContactDto;
import com.store.user.ShipmentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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
                        @NotNull ShipmentMethod shipmentMethod, @Size(max = 100) String parcelLockerCode,
                        @Valid AddressInput address, @NotNull PaymentMethod paymentMethod) {
    }

    /** In the body, not the URL, so emails and order numbers stay out of access logs and browser history. */
    public record Track(@NotBlank @Size(max = 30) String number, @NotBlank @Size(max = 255) String email) {
    }

    public record Note(@Size(max = 1000) String note) {
    }

    public record StatusChange(@NotNull OrderStatus status, @Size(max = 1000) String note) {
    }

    public record Shipment(@NotBlank @Size(max = 100) String carrier, @NotBlank @Size(max = 100) String trackingNumber) {
    }

    public record ContactCorrection(@NotNull @Valid ContactDto contact, @Valid AddressInput address,
                                    @Size(max = 100) String parcelLockerCode) {
    }

    /** Shorter than the column (1000), because the history note adds a prefix. */
    public record Cancel(@NotBlank @Size(max = 900) String reason) {
    }

    public record ReturnShipment(@NotBlank @Size(max = 100) String returnTrackingNumber) {
    }

    public record ReturnItem(@NotNull Long orderItemId, @NotNull @Min(0) Integer restockQuantity) {
    }

    public record ReturnReceived(@Size(max = 50) @Valid List<@NotNull ReturnItem> items, @Size(max = 900) String note) {
    }

    public record Refund(@DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
                         @NotBlank @Size(max = 255) String reference) {
    }
}
