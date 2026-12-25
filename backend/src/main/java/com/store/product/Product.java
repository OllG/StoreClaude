package com.store.product;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * stock and soldCount are insert-only here: they change exclusively through the atomic UPDATE queries in
 * {@link ProductRepository} (rule 1), never by setting the field and saving.
 */
@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description = "";

    @Column(name = "image_url")
    private String imageUrl;

    @Column(nullable = false)
    private String category;

    @Column(name = "regular_price", nullable = false)
    private BigDecimal regularPrice;

    @Column(name = "cost_price", nullable = false)
    private BigDecimal costPrice;

    @Column(nullable = false, updatable = false)
    private int stock;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold = 5;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductStatus status = ProductStatus.ACTIVE;

    /** Set when a PHASING_OUT product became INACTIVE by selling out; returned stock then brings it back. */
    @Column(name = "auto_deactivated", nullable = false)
    private boolean autoDeactivated;

    @Column(name = "sold_count", nullable = false, updatable = false)
    private int soldCount;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public StockState stockState() {
        if (stock <= 0) {
            return StockState.OUT;
        }
        return stock <= lowStockThreshold ? StockState.LOW : StockState.IN_STOCK;
    }
}
