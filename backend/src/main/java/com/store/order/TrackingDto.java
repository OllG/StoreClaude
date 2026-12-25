package com.store.order;

import com.store.user.ShipmentMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * What public tracking shows. Deliberately without name, email, phone, address, parcel locker, user id and refund
 * reference: anyone who learns an order number and an email can see this.
 */
public record TrackingDto(String orderNumber, OrderStatus status, OrderGroup group, Instant createdAt,
                          ShipmentMethod shipmentMethod, String carrier, String trackingNumber,
                          List<OrderItemDto> items, BigDecimal totalAmount, PaymentMethod paymentMethod,
                          Instant paymentDueAt, Instant paidAt, String cancellationReason, Instant cancelledAt,
                          String returnTrackingNumber, Instant returnReceivedAt, BigDecimal refundAmount,
                          Instant refundedAt, Instant returnUntil, List<HistoryDto> history) {

    /** Needs an open transaction (touches lazy associations). */
    public static TrackingDto from(Order o) {
        return new TrackingDto(o.getOrderNumber(), o.getStatus(), o.getStatus().group(), o.getCreatedAt(),
                o.getShipmentMethod(), o.getCarrier(), o.getTrackingNumber(),
                o.getItems().stream().map(OrderItemDto::from).toList(), o.getTotalAmount(), o.getPaymentMethod(),
                o.getPaymentDueAt(), o.getPaidAt(), o.getCancellationReason(), o.getCancelledAt(),
                o.getReturnTrackingNumber(), o.getReturnReceivedAt(), o.getRefundAmount(), o.getRefundedAt(), o.returnDeadline(),
                o.getHistory().stream().map(h -> HistoryDto.from(h, false)).toList());
    }
}
