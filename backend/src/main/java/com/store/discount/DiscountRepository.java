package com.store.discount;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DiscountRepository extends JpaRepository<Discount, Long> {

    /** Discounts active at {@code now} for the given products (at most one each, overlaps are rejected). */
    @Query("""
            select d from Discount d where d.product.id in :productIds and d.startsAt <= :now and d.endsAt > :now""")
    List<Discount> findActive(@Param("productIds") Collection<Long> productIds, @Param("now") Instant now);

    @Query("select d from Discount d join fetch d.product where d.startsAt <= :now and d.endsAt > :now")
    List<Discount> findAllActive(@Param("now") Instant now);

    /** Any other discount of the product whose period intersects [start, end). Pass -1 as excludeId for none. */
    @Query("""
            select count(d) > 0 from Discount d where d.product.id = :productId and d.id <> :excludeId
            and d.startsAt < :end and d.endsAt > :start""")
    boolean existsOverlapping(@Param("productId") long productId, @Param("start") Instant start,
                              @Param("end") Instant end, @Param("excludeId") long excludeId);

    /** True if a current or future fixed-price discount of the product is not below {@code price}. */
    @Query("""
            select count(d) > 0 from Discount d where d.product.id = :productId
            and d.type = com.store.discount.DiscountType.PRICE and d.endsAt > :now and d.value >= :price""")
    boolean existsFixedPriceNotBelow(@Param("productId") long productId, @Param("price") BigDecimal price,
                                     @Param("now") Instant now);

    @Query("""
            select d from Discount d join fetch d.product left join fetch d.createdBy
            where (:productId is null or d.product.id = :productId) order by d.startsAt desc, d.id desc""")
    List<Discount> findAllFiltered(@Param("productId") Long productId);
}
