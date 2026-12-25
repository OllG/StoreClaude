package com.store.order;

import com.store.user.ShipmentMethod;
import com.store.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", nullable = false, unique = true)
    private String orderNumber;

    /** Null for a guest order. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "contact_first_name", nullable = false)
    private String contactFirstName;
    @Column(name = "contact_last_name", nullable = false)
    private String contactLastName;
    @Column(name = "contact_email", nullable = false)
    private String contactEmail;
    @Column(name = "contact_phone", nullable = false)
    private String contactPhone = "";

    @Column(name = "ship_street")
    private String shipStreet;
    @Column(name = "ship_city")
    private String shipCity;
    @Column(name = "ship_postal_code")
    private String shipPostalCode;
    @Column(name = "ship_country")
    private String shipCountry;

    @Enumerated(EnumType.STRING)
    @Column(name = "shipment_method", nullable = false)
    private ShipmentMethod shipmentMethod;

    @Column(name = "parcel_locker_code")
    private String parcelLockerCode;
    private String carrier;
    @Column(name = "tracking_number")
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.AWAITING_PAYMENT;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount;
    @Column(name = "total_cost", nullable = false)
    private BigDecimal totalCost;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private PaymentMethod paymentMethod;
    /** Visitor address, only while unpaid; for the per-address limits. Never returned by the API. */
    @Column(name = "client_ip")
    private String clientIp;
    /** While unpaid, the order is cancelled automatically after this moment. */
    @Column(name = "payment_due_at")
    private Instant paymentDueAt;
    @Column(name = "paid_at")
    private Instant paidAt;
    @Column(name = "cancellation_reason")
    private String cancellationReason;
    @Column(name = "cancelled_at")
    private Instant cancelledAt;
    @Column(name = "return_tracking_number")
    private String returnTrackingNumber;
    @Column(name = "return_received_at")
    private Instant returnReceivedAt;
    @Column(name = "refund_amount")
    private BigDecimal refundAmount;
    @Column(name = "refund_reference")
    private String refundReference;
    @Column(name = "refunded_at")
    private Instant refundedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<OrderStatusHistory> history = new ArrayList<>();

    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
    }

    /** True when the buyer had already received it, so a parcel on its way back is a return, not a cancellation. */
    public boolean wasDelivered() {
        return history.stream().anyMatch(h -> h.getStatus() == OrderStatus.DELIVERED);
    }

    /** How long after delivery the buyer can start a return. */
    public static final Duration RETURN_PERIOD = Duration.ofDays(14);

    /** Until when this order can be returned; null unless it is delivered. */
    public Instant returnDeadline() {
        if (status != OrderStatus.DELIVERED) {
            return null;
        }
        return history.stream().filter(h -> h.getStatus() == OrderStatus.DELIVERED).map(OrderStatusHistory::getChangedAt)
                .min(Instant::compareTo).map(t -> t.plus(RETURN_PERIOD)).orElse(null);
    }

    public void addHistory(OrderStatusHistory entry) {
        entry.setOrder(this);
        history.add(entry);
    }

    public String contactFullName() {
        return contactFirstName + " " + contactLastName;
    }
}
