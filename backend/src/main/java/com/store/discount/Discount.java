package com.store.discount;

import com.store.product.Product;
import com.store.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "discounts")
@Getter
@Setter
@NoArgsConstructor
public class Discount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DiscountType type;

    /** Percent (1-99) or the fixed price, depending on type. */
    @Column(nullable = false)
    private BigDecimal value;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    public boolean isActiveAt(Instant now) {
        return !startsAt.isAfter(now) && endsAt.isAfter(now);
    }

    /** The price a customer pays for a product with this regular price while the discount is active. */
    public BigDecimal priceFor(BigDecimal regularPrice) {
        if (type == DiscountType.PRICE) {
            return value.setScale(2, RoundingMode.HALF_UP);
        }
        return regularPrice.multiply(BigDecimal.valueOf(100).subtract(value))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
