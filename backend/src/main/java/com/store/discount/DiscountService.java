package com.store.discount;

import com.store.common.AuditService;
import com.store.common.BadRequestException;
import com.store.common.ConflictException;
import com.store.common.NotFoundException;
import com.store.product.Product;
import com.store.product.ProductRepository;
import com.store.user.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DiscountService {

    private final DiscountRepository discounts;
    private final ProductRepository products;
    private final UserRepository users;
    private final Clock clock;
    private final AuditService audit;

    public DiscountService(DiscountRepository discounts, ProductRepository products, UserRepository users, Clock clock,
                           AuditService audit) {
        this.discounts = discounts;
        this.products = products;
        this.users = users;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<DiscountDto> list(Long productId, boolean activeOnly) {
        Instant now = clock.instant();
        return discounts.findAllFiltered(productId).stream().filter(d -> !activeOnly || d.isActiveAt(now))
                .map(d -> DiscountDto.from(d, now)).toList();
    }

    public DiscountDto create(DiscountRequest req, long actorId) {
        Discount d = new Discount();
        d.setCreatedBy(users.getReferenceById(actorId));
        DiscountDto created = save(d, req, -1);
        audit.record(actorId, "DISCOUNT_CREATED", "DISCOUNT", d.getId(), summary(d));
        return created;
    }

    public DiscountDto update(long id, DiscountRequest req, long actorId) {
        Discount d = discounts.findById(id).orElseThrow(() -> new NotFoundException("Discount not found"));
        String before = summary(d);
        DiscountDto updated = save(d, req, id);
        audit.record(actorId, "DISCOUNT_CHANGED", "DISCOUNT", id, before + " -> " + summary(d));
        return updated;
    }

    public void delete(long id, long actorId) {
        Discount d = discounts.findById(id).orElseThrow(() -> new NotFoundException("Discount not found"));
        discounts.delete(d);
        audit.record(actorId, "DISCOUNT_DELETED", "DISCOUNT", id, summary(d));
    }

    private static String summary(Discount d) {
        return "product %d, %s %s, %s to %s".formatted(d.getProduct().getId(), d.getType(), d.getValue(),
                d.getStartsAt(), d.getEndsAt());
    }

    private DiscountDto save(Discount d, DiscountRequest req, long selfId) {
        Product product = products.findForUpdate(req.productId())
                .orElseThrow(() -> new NotFoundException("Product not found"));
        // The row lock above makes the overlap check and the insert atomic per product.
        validate(req, product);
        if (discounts.existsOverlapping(product.getId(), req.startsAt(), req.endsAt(), selfId)) {
            throw new ConflictException("DISCOUNT_OVERLAP", "This product already has a discount in that period");
        }
        d.setProduct(product);
        d.setType(req.type());
        d.setValue(req.value().setScale(2, java.math.RoundingMode.HALF_UP));
        d.setStartsAt(req.startsAt());
        d.setEndsAt(req.endsAt());
        Discount saved = discounts.saveAndFlush(d);
        return DiscountDto.from(saved, clock.instant());
    }

    private static void validate(DiscountRequest req, Product product) {
        if (!req.endsAt().isAfter(req.startsAt())) {
            throw new BadRequestException("endsAt must be after startsAt");
        }
        BigDecimal v = req.value();
        if (req.type() == DiscountType.PERCENT) {
            if (v.compareTo(BigDecimal.ONE) < 0 || v.compareTo(BigDecimal.valueOf(99)) > 0) {
                throw new BadRequestException("Percent must be between 1 and 99");
            }
        } else if (v.signum() <= 0 || v.compareTo(product.getRegularPrice()) >= 0) {
            throw new BadRequestException("Discount price must be above 0 and below the regular price");
        }
    }
}
