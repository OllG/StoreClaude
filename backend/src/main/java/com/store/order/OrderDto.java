package com.store.order;

import com.store.common.AddressInput;
import com.store.common.ContactDto;
import com.store.user.ShipmentMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderDto(Long id, String orderNumber, OrderStatus status, OrderGroup group, Instant createdAt,
                       Long userId, ContactDto contact, AddressInput shippingAddress, ShipmentMethod shipmentMethod,
                       String parcelLockerCode, String carrier, String trackingNumber, List<OrderItemDto> items,
                       BigDecimal totalAmount, PaymentMethod paymentMethod, Instant paymentDueAt, Instant paidAt, String cancellationReason, Instant cancelledAt,
                       String returnTrackingNumber, Instant returnReceivedAt, BigDecimal refundAmount,
                       String refundReference, Instant refundedAt, Instant returnUntil, List<HistoryDto> history) {

    /** Needs an open transaction (touches lazy associations). showActors=false hides staff names and notes in history. */
    public static OrderDto from(Order o, boolean showActors) {
        AddressInput address = o.getShipStreet() == null ? null
                : new AddressInput(o.getShipStreet(), o.getShipCity(), o.getShipPostalCode(), o.getShipCountry());
        return new OrderDto(o.getId(), o.getOrderNumber(), o.getStatus(), o.getStatus().group(), o.getCreatedAt(),
                o.getUser() == null ? null : o.getUser().getId(),
                new ContactDto(o.getContactFirstName(), o.getContactLastName(), o.getContactEmail(),
                        o.getContactPhone()),
                address, o.getShipmentMethod(), o.getParcelLockerCode(), o.getCarrier(), o.getTrackingNumber(),
                o.getItems().stream().map(OrderItemDto::from).toList(), o.getTotalAmount(),
                o.getPaymentMethod(), o.getPaymentDueAt(), o.getPaidAt(),
                o.getCancellationReason(), o.getCancelledAt(), o.getReturnTrackingNumber(), o.getReturnReceivedAt(),
                o.getRefundAmount(), o.getRefundReference(), o.getRefundedAt(), o.returnDeadline(),
                o.getHistory().stream().map(h -> HistoryDto.from(h, showActors)).toList());
    }
}
