package com.store.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** Does nothing if the name exists in any letter case, also when another request is adding it right now. */
    @Modifying
    @Query(value = "insert into categories (name) values (:name) on conflict do nothing", nativeQuery = true)
    void insertIfMissing(@Param("name") String name);

    @Query("select c from Category c where lower(c.name) = lower(:name)")
    Category findByName(@Param("name") String name);

    @Query("select count(p) from Product p join p.categories c where c.id = :id")
    long countProducts(@Param("id") long id);

    @Query("select new com.store.product.CategoryController$CategoryDto(c.id, c.name, "
            + "(select count(p) from Product p join p.categories x where x.id = c.id)) "
            + "from Category c order by lower(c.name)")
    List<CategoryController.CategoryDto> findAllWithCounts();
}
