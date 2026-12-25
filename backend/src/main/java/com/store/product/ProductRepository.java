package com.store.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Stock changes happen ONLY through the three modifying queries below. They flush pending changes first but do
 * NOT clear the persistence context: entities loaded earlier in the same transaction hold stale stock, so
 * re-read with entityManager.refresh(...) if you need the new value. All three bump the version column so a
 * concurrent admin edit of the same product fails with an optimistic lock instead of overwriting stock.
 */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    /** Rule 1. Returns 1 on success, 0 if there is not enough stock or the product is INACTIVE. */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Product p set p.stock = p.stock - :q, p.soldCount = p.soldCount + :q, p.version = p.version + 1
            where p.id = :id and p.stock >= :q and p.status <> com.store.product.ProductStatus.INACTIVE""")
    int decrementStock(@Param("id") long id, @Param("q") int quantity);

    /** Adds stock back (restock delivery or restocked return). */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock + :q, p.version = p.version + 1 where p.id = :id")
    int incrementStock(@Param("id") long id, @Param("q") int quantity);

    /** Rule 3: a PHASING_OUT product with no stock left becomes INACTIVE. Returns 1 if it changed. */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Product p set p.status = com.store.product.ProductStatus.INACTIVE, p.version = p.version + 1
            where p.id = :id and p.stock = 0 and p.status = com.store.product.ProductStatus.PHASING_OUT""")
    int deactivateIfSoldOut(@Param("id") long id);

    /** Row lock that serializes price changes and discount writes of one product. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(@Param("id") long id);

    List<Product> findByIdInAndStatusNot(Collection<Long> ids, ProductStatus status);

    @Query("select distinct p.category from Product p where p.status <> com.store.product.ProductStatus.INACTIVE order by p.category")
    List<String> findVisibleCategories();
}
