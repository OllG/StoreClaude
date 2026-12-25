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

    /** Guest orders only: an account has its own limit. */
    long countByUserIsNullAndContactEmailAndStatus(String contactEmail, OrderStatus status);

    long countByUserIdAndStatus(Long userId, OrderStatus status);

    long countByUserIsNullAndClientIpAndStatus(String clientIp, OrderStatus status);

    /** Pieces held by the unpaid orders from one address. */
    @Query("""
            select coalesce(sum(i.quantity), 0) from OrderItem i
            where i.order.clientIp = :ip and i.order.status = com.store.order.OrderStatus.AWAITING_PAYMENT""")
    long reservedPieces(@Param("ip") String clientIp);

    /** Pieces held by the unpaid orders of one account. */
    @Query("""
            select coalesce(sum(i.quantity), 0) from OrderItem i
            where i.order.user.id = :userId and i.order.status = com.store.order.OrderStatus.AWAITING_PAYMENT""")
    long reservedPiecesOfUser(@Param("userId") long userId);

    /** Only the id, so that the entity is first loaded with its row lock. */
    @Query("select o.id from Order o where o.orderNumber = :number and lower(o.contactEmail) = lower(:email)")
    Optional<Long> findIdByNumberAndEmail(@Param("number") String number, @Param("email") String email);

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
