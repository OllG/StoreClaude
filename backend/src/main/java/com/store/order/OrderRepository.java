package com.store.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Order> findByOrderNumberAndContactEmailIgnoreCase(String orderNumber, String email);

    /**
     * Loads the order with a row lock (SELECT ... FOR UPDATE). Every state change takes it first, so two
     * concurrent cancel/receive calls on one order are serialized and the second sees the new status.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findForUpdate(@Param("id") long id);

    long countByContactEmailAndStatus(String contactEmail, OrderStatus status);

    /** Unpaid orders whose payment deadline has passed. */
    @Query("""
            select o.id from Order o
            where o.status = com.store.order.OrderStatus.AWAITING_PAYMENT and o.paymentDueAt <= :now
            order by o.id""")
    List<Long> findOverdueUnpaidIds(@Param("now") Instant now);

    /** Product ids with their sold quantity since a moment, excluding the given statuses, best first. */
    @Query("""
            select oi.product.id, sum(oi.quantity) from OrderItem oi
            where oi.order.createdAt >= :since and oi.order.status not in :excluded
            group by oi.product.id order by sum(oi.quantity) desc, oi.product.id asc""")
    List<Object[]> popularProductIds(@Param("since") Instant since,
                                     @Param("excluded") Collection<OrderStatus> excluded, Pageable pageable);
}
