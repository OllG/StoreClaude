package com.store.product;

import com.store.discount.Discount;
import com.store.discount.DiscountRepository;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class HomeService {

    private static final int POPULAR_LIMIT = 8;

    private final ProductRepository products;
    private final DiscountRepository discounts;
    private final OrderRepository orders;
    private final ProductService productService;
    private final Clock clock;

    public HomeService(ProductRepository products, DiscountRepository discounts, OrderRepository orders,
                       ProductService productService, Clock clock) {
        this.products = products;
        this.discounts = discounts;
        this.orders = orders;
        this.productService = productService;
        this.clock = clock;
    }

    public HomeController.HomeDto home() {
        var now = clock.instant();
        List<Product> discounted = discounts.findAllActive(now).stream().map(Discount::getProduct)
                .filter(p -> p.getStatus() != ProductStatus.INACTIVE).distinct().toList();

        // Top sellers of the last 30 days (non-cancelled orders); fetch extra ids because inactive ones are dropped.
        List<Long> ids = orders.popularProductIds(now.minus(Duration.ofDays(30)), OrderStatus.CANCELLATION_STATUSES,
                PageRequest.of(0, POPULAR_LIMIT * 4)).stream().map(r -> (Long) r[0]).toList();
        Map<Long, Product> popular = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            Map<Long, Product> byId = new LinkedHashMap<>();
            products.findByIdInAndStatusNot(ids, ProductStatus.INACTIVE).forEach(p -> byId.put(p.getId(), p));
            for (Long id : ids) {
                Product p = byId.get(id);
                if (p != null && popular.size() < POPULAR_LIMIT) {
                    popular.put(id, p);
                }
            }
        }
        return new HomeController.HomeDto(productService.toDtos(discounted),
                productService.toDtos(new ArrayList<>(popular.values())));
    }
}
