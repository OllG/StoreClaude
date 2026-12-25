package com.store.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockDeliveryRepository extends JpaRepository<StockDelivery, Long> {

    List<StockDelivery> findByProductIdOrderByIdAsc(Long productId);
}
