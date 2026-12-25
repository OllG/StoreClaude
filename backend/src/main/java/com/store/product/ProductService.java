package com.store.product;

import com.store.common.AuditService;
import com.store.common.ConflictException;
import com.store.common.NotFoundException;
import com.store.common.PageDto;
import com.store.discount.Discount;
import com.store.discount.DiscountInfo;
import com.store.discount.DiscountRepository;
import com.store.discount.DiscountType;
import com.store.user.User;
import com.store.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Objects;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProductService {

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final DiscountRepository discounts;
    private final StockDeliveryRepository deliveries;
    private final UserRepository users;
    private final EntityManager em;
    private final Clock clock;
    private final AuditService audit;

    public ProductService(CategoryRepository categories, ProductRepository products, DiscountRepository discounts,
                          StockDeliveryRepository deliveries, UserRepository users, EntityManager em, Clock clock, AuditService audit) {
        this.audit = audit;
        this.products = products;
        this.discounts = discounts;
        this.categories = categories;
        this.deliveries = deliveries;
        this.users = users;
        this.em = em;
        this.clock = clock;
    }

    // ---- public ----

    @Transactional(readOnly = true)
    public Page<ProductDto> listPublic(String q, String category, String sort, Integer page, Integer size) {
        Specification<Product> spec = search(q, null, category, true);
        Sort order = switch (sort == null ? "name" : sort) {
            case "priceAsc", "priceDesc" -> {
                // Ordered inside the query: the effective price is not a column.
                spec = spec.and(byEffectivePrice("priceAsc".equals(sort), clock.instant()));
                yield Sort.unsorted();
            }
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            default -> Sort.by("name", "id");
        };
        Page<Product> result = products.findAll(spec, PageDto.pageable(page, size, order));
        return new PageImpl<>(toDtos(result.getContent()), result.getPageable(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return products.findVisibleCategories();
    }

    @Transactional(readOnly = true)
    public ProductDto getPublic(long id) {
        Product p = find(id);
        if (p.getStatus() == ProductStatus.INACTIVE) {
            throw new NotFoundException("Product not found");
        }
        return toDtos(List.of(p)).getFirst();
    }

    // ---- admin ----

    @Transactional(readOnly = true)
    public Page<AdminProductDto> listAdmin(String q, ProductStatus status, Pageable pageable) {
        Page<Product> page = products.findAll(search(q, status, null, false), pageable);
        return new PageImpl<>(toAdminDtos(page.getContent()), pageable,
                page.getTotalElements());
    }

    public AdminProductDto create(ProductRequests.Create req, Long actorId) {
        Product p = new Product();
        apply(p, req.name(), req.description(), req.imageUrl(), req.regularPrice(), req.costPrice(),
                req.lowStockThreshold());
        p.setStock(req.stock());
        p.setCategories(categoriesNamed(req.categories()));
        p.setCreatedAt(clock.instant());
        products.saveAndFlush(p);
        audit.record(actorId, "PRODUCT_CREATED", "PRODUCT", p.getId(), p.getName() + ", price " + p.getRegularPrice());
        return admin(p);
    }

    public AdminProductDto update(long id, ProductRequests.Update req, Long actorId) {
        Product p = lock(id);
        Map<String, Object> before = audited(p);
        requireAboveFixedDiscounts(id, req.regularPrice());
        apply(p, req.name(), req.description(), req.imageUrl(), req.regularPrice(), req.costPrice(),
                req.lowStockThreshold());
        p.setCategories(categoriesNamed(req.categories()));
        products.flush();
        audit.record(actorId, "PRODUCT_CHANGED", "PRODUCT", id, changes(before, audited(p)));
        return admin(p);
    }

    public AdminProductDto changeStatus(long id, ProductStatus status, Long actorId) {
        Product p = find(id);
        audit.record(actorId, "PRODUCT_STATUS_CHANGED", "PRODUCT", id, p.getStatus() + " -> " + status);
        p.setStatus(status);
        p.setAutoDeactivated(false); // an explicit decision replaces the automatic one
        products.flush();
        if (status == ProductStatus.PHASING_OUT) {
            products.deactivateIfSoldOut(id);
            em.refresh(p);
        }
        return admin(p);
    }

    public AdminProductDto changePrice(long id, BigDecimal regularPrice, Long actorId) {
        Product p = lock(id);
        requireAboveFixedDiscounts(id, regularPrice);
        audit.record(actorId, "PRICE_CHANGED", "PRODUCT", id, p.getRegularPrice() + " -> " + regularPrice);
        p.setRegularPrice(regularPrice);
        products.flush();
        return admin(p);
    }

    public AdminProductDto restock(long id, int quantity, String note, long actorId) {
        Product p = find(id);
        products.incrementStock(id, quantity);
        StockDelivery d = new StockDelivery();
        d.setProduct(p);
        d.setQuantity(quantity);
        d.setSource(StockSource.DELIVERY);
        d.setNote(note);
        d.setCreatedBy(users.getReferenceById(actorId));
        d.setCreatedAt(clock.instant());
        deliveries.save(d);
        em.refresh(p);
        return admin(p);
    }

    // ---- mapping ----

    /** Public DTOs for a batch of products with one discount query. */
    @Transactional(readOnly = true)
    public List<ProductDto> toDtos(Collection<Product> list) {
        Map<Long, Discount> active = activeDiscounts(list);
        return list.stream().map(p -> {
            Discount d = active.get(p.getId());
            return new ProductDto(p.getId(), p.getName(), p.getDescription(), p.getImageUrl(), p.categoryNames(),
                    p.getRegularPrice(), price(p, d), d == null ? null : DiscountInfo.from(d), p.getStock(),
                    p.getLowStockThreshold(), p.stockState(), p.getStatus());
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminProductDto> toAdminDtos(Collection<Product> list) {
        Map<Long, Discount> active = activeDiscounts(list);
        return list.stream().map(p -> {
            Discount d = active.get(p.getId());
            return new AdminProductDto(p.getId(), p.getName(), p.getDescription(), p.getImageUrl(), p.categoryNames(),
                    p.getRegularPrice(), price(p, d), d == null ? null : DiscountInfo.from(d), p.getStock(),
                    p.getLowStockThreshold(), p.stockState(), p.getStatus(), p.getCostPrice(), p.getSoldCount(),
                    p.getCreatedAt());
        }).toList();
    }

    /** The server-side price for a product right now: the active discount price or the regular price. */
    @Transactional(readOnly = true)
    public BigDecimal effectivePrice(Product p) {
        return price(p, activeDiscounts(List.of(p)).get(p.getId()));
    }

    private AdminProductDto admin(Product p) {
        return toAdminDtos(List.of(p)).getFirst();
    }

    private Map<Long, Discount> activeDiscounts(Collection<Product> list) {
        Map<Long, Discount> map = new HashMap<>();
        if (list.isEmpty()) {
            return map;
        }
        List<Long> ids = list.stream().map(Product::getId).toList();
        discounts.findActive(ids, clock.instant()).forEach(d -> map.put(d.getProduct().getId(), d));
        return map;
    }

    private static BigDecimal price(Product p, Discount d) {
        return d == null ? p.getRegularPrice() : d.priceFor(p.getRegularPrice());
    }

    private static Map<String, Object> audited(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getName());
        m.put("price", p.getRegularPrice());
        m.put("cost", p.getCostPrice());
        m.put("categories", String.join(", ", p.categoryNames()));
        m.put("low stock threshold", p.getLowStockThreshold());
        m.put("image", p.getImageUrl());
        m.put("description", p.getDescription());
        return m;
    }

    /** "price: 10.00 -> 12.50; ..." for the fields that differ. Long texts are cut, so every change stays visible. */
    private static String changes(Map<String, Object> before, Map<String, Object> after) {
        List<String> parts = new ArrayList<>();
        after.forEach((field, value) -> {
            Object old = before.get(field);
            boolean same = old instanceof BigDecimal a && value instanceof BigDecimal b
                    ? a.compareTo(b) == 0 : Objects.equals(old, value);
            if (!same) {
                parts.add(field + ": " + shorten(old) + " -> " + shorten(value));
            }
        });
        return parts.isEmpty() ? "no changes" : String.join("; ", parts);
    }

    private static String shorten(Object value) {
        String s = String.valueOf(value);
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }

    private Product find(long id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("Product not found"));
    }

    private Product lock(long id) {
        return products.findForUpdate(id).orElseThrow(() -> new NotFoundException("Product not found"));
    }

    private void requireAboveFixedDiscounts(long productId, BigDecimal regularPrice) {
        if (discounts.existsFixedPriceNotBelow(productId, regularPrice, clock.instant())) {
            throw new ConflictException("CONFLICT", "The regular price must be above the fixed price of every "
                    + "current or scheduled discount; change or delete that discount first");
        }
    }

    /** Orders by the price a customer pays at {@code now}; adds no filter. */
    private static Specification<Product> byEffectivePrice(boolean ascending, Instant now) {
        return (root, query, cb) -> {
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                Subquery<BigDecimal> discounted = query.subquery(BigDecimal.class);
                Root<Discount> d = discounted.from(Discount.class);
                Expression<BigDecimal> percentPrice = cb.function("round", BigDecimal.class,
                        cb.quot(cb.prod(root.<BigDecimal>get("regularPrice"),
                                cb.diff(BigDecimal.valueOf(100), d.<BigDecimal>get("value"))),
                                BigDecimal.valueOf(100)).as(BigDecimal.class),
                        cb.literal(2));
                Expression<BigDecimal> price = cb.<BigDecimal>selectCase()
                        .when(cb.equal(d.get("type"), DiscountType.PERCENT), percentPrice)
                        .otherwise(d.<BigDecimal>get("value"));
                // At most one discount is active; min() only turns the result into a single value.
                discounted.select(cb.min(price)).where(cb.equal(d.get("product"), root),
                        cb.lessThanOrEqualTo(d.<Instant>get("startsAt"), now),
                        cb.greaterThan(d.<Instant>get("endsAt"), now));
                Expression<BigDecimal> effective = cb.coalesce(discounted, root.<BigDecimal>get("regularPrice"));
                query.orderBy(ascending ? cb.asc(effective) : cb.desc(effective), cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }

    /** The categories with these names; a name that does not exist yet becomes a new category. */
    private Set<Category> categoriesNamed(List<String> names) {
        Set<Category> found = new HashSet<>();
        // sorted, so two requests adding the same new names cannot block each other
        names.stream().map(String::trim).sorted(String.CASE_INSENSITIVE_ORDER).forEach(name -> {
            categories.insertIfMissing(name);
            found.add(categories.findByName(name));
        });
        return found;
    }

    private static void apply(Product p, String name, String description, String imageUrl,
                              BigDecimal regularPrice, BigDecimal costPrice, Integer threshold) {
        p.setName(name.trim());
        p.setDescription(description == null ? "" : description);
        p.setImageUrl(imageUrl == null || imageUrl.isBlank() ? null : imageUrl.trim());
        p.setRegularPrice(regularPrice);
        p.setCostPrice(costPrice);
        if (threshold != null) {
            p.setLowStockThreshold(threshold);
        }
    }

    private static Specification<Product> search(String q, ProductStatus status, String category, boolean visibleOnly) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (visibleOnly) {
                ps.add(root.get("status").in(EnumSet.of(ProductStatus.ACTIVE, ProductStatus.PHASING_OUT)));
            }
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (category != null && !category.isBlank()) {
                ps.add(cb.equal(root.join("categories").get("name"), category));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("name")), like), cb.like(cb.lower(root.get("description")), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }
}
