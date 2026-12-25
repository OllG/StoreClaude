package com.store.order;

import com.store.product.Product;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "order_items")
@Getter
@Setter
@NoArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    /** Price snapshot at order time. */
    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    /** Cost snapshot at order time. */
    @Column(name = "unit_cost", nullable = false)
    private BigDecimal unitCost;

    @Column(name = "returned_quantity", nullable = false)
    private int returnedQuantity;

    @Column(name = "restocked_quantity", nullable = false)
    private int restockedQuantity;

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
