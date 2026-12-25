package com.store.order;

import com.store.common.AddressInput;
import com.store.common.AuditService;
import com.store.common.ClientIp;
import com.store.common.BadRequestException;
import com.store.common.ConflictException;
import com.store.common.ContactDto;
import com.store.common.EmailsPerIp;
import com.store.common.NotFoundException;
import com.store.product.Product;
import com.store.product.ProductDto;
import com.store.product.ProductRepository;
import com.store.product.ProductService;
import com.store.product.ProductStatus;
import com.store.product.StockDelivery;
import com.store.product.StockDeliveryRepository;
import com.store.product.StockSource;
import com.store.user.ShipmentMethod;
import com.store.user.User;
import com.store.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orders: placing (rules 1, 2, 10, 11), the status machine (rule 5), cancellation paths (rule 5a) and manual
 * payment/refund (rule 6). Every method is one transaction. Every state change locks the order row first and
 * validates the current status, which is what makes "stock returned exactly once" hold under concurrency.
 * <p>
 * Actor ids are passed in by the controllers (or the seeder); null means system/guest.
 */
@Service
@Transactional
public class OrderService {

    static final int MAX_PER_PRODUCT = 10;
    private static final String RETURN_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    static final int MAX_UNITS_PER_ORDER = 50;

    private final OrderRepository orders;
    private final ProductRepository products;
    private final ProductService productService;
    private final StockDeliveryRepository deliveries;
    private final UserRepository users;
    private final EntityManager em;
    private final Clock clock;
    private final OrderProperties properties;
    private final OrderNumberGenerator numbers;
    private final AuditService audit;
    private final OrderLimitsService limits;
    private final ApplicationEventPublisher events;
    private final EmailsPerIp emailsPerIp;
    private final SecureRandom random = new SecureRandom();

    public OrderService(OrderRepository orders, ProductRepository products, ProductService productService,
                        StockDeliveryRepository deliveries, UserRepository users, EntityManager em, Clock clock,
                        OrderProperties properties, OrderNumberGenerator numbers, AuditService audit, OrderLimitsService limits, ApplicationEventPublisher events, EmailsPerIp emailsPerIp) {
        this.emailsPerIp = emailsPerIp;
        this.orders = orders;
        this.products = products;
        this.productService = productService;
        this.deliveries = deliveries;
        this.users = users;
        this.em = em;
        this.clock = clock;
        this.properties = properties;
        this.numbers = numbers;
        this.audit = audit;
        this.limits = limits;
        this.events = events;
    }

    // ================= public / customer =================

    /** Places an order. userId is the logged-in user (any role) or null for a guest. Returns the public view. */
    public OrderDto place(OrderRequests.Place req, Long userId, String ip) {
        validateShipment(req.shipmentMethod(), req.parcelLockerCode(), req.address());

        // Merge duplicate products, sorted by id: concurrent orders lock product rows in the same order.
        Map<Long, Integer> wanted = new TreeMap<>();
        for (OrderRequests.Item item : req.items()) {
            if (item.quantity() == null || item.quantity() <= 0) {
                throw new BadRequestException("Quantity must be at least 1");
            }
            wanted.merge(item.productId(), item.quantity(), Integer::sum);
        }
        // Checked after merging, so repeated lines cannot get around the limits.
        if (wanted.values().stream().anyMatch(q -> q > MAX_PER_PRODUCT)) {
            throw new BadRequestException("You can order at most " + MAX_PER_PRODUCT + " pieces of one product");
        }
        if (wanted.values().stream().mapToInt(Integer::intValue).sum() > MAX_UNITS_PER_ORDER) {
            throw new BadRequestException("You can order at most " + MAX_UNITS_PER_ORDER + " pieces in one order");
        }
        // a signed-in buyer orders with the account's email; the one sent by the client is ignored
        User user = userId == null ? null : users.findById(userId).orElse(null);
        String email = (user != null ? user.getEmail() : req.contact().email().trim()).toLowerCase(Locale.ROOT);
        requireEmailNotOfAnotherAccount(email, userId);
        String network = ip == null ? null : ClientIp.network(ip);
        if (ip != null && userId == null) {
            emailsPerIp.use(ip, email);
        }
        requireWithinUnpaidLimits(userId, email, network, wanted.values().stream().mapToInt(Integer::intValue).sum());
        Map<Long, Product> byId = new HashMap<>();
        products.findAllById(wanted.keySet()).forEach(p -> byId.put(p.getId(), p));
        for (Long id : wanted.keySet()) {
            Product p = byId.get(id);
            if (p == null) {
                throw new NotFoundException("Product " + id + " not found");
            }
            if (p.getStatus() == ProductStatus.INACTIVE) {
                throw new InsufficientStockException(p.getName(), 0);
            }
        }
        // Rule 2: server-side prices (active discount or regular price); anything the client sent is ignored.
        Map<Long, BigDecimal> prices = new HashMap<>();
        for (ProductDto dto : productService.toDtos(byId.values())) {
            prices.put(dto.id(), dto.price());
        }

        Instant now = clock.instant();
        Order order = new Order();
        order.setUser(user);
        ContactDto c = req.contact();
        order.setContactFirstName(c.firstName().trim());
        order.setContactLastName(c.lastName().trim());
        order.setContactEmail(email);
        order.setContactPhone(c.phone() == null ? "" : c.phone().trim());
        applyShipment(order, req.shipmentMethod(), req.parcelLockerCode(), req.address());

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> e : wanted.entrySet()) {
            Product p = byId.get(e.getKey());
            int q = e.getValue();
            // Rule 1: atomic conditional UPDATE; 0 rows = not enough stock -> the whole order rolls back (409).
            if (products.decrementStock(p.getId(), q) == 0) {
                em.refresh(p);
                throw new InsufficientStockException(p.getName(), p.getStatus() == ProductStatus.INACTIVE ? 0 : p.getStock());
            }
            products.deactivateIfSoldOut(p.getId());

            OrderItem item = new OrderItem();
            item.setProduct(p);
            item.setProductName(p.getName());
            item.setQuantity(q);
            item.setUnitPrice(prices.get(p.getId()));
            item.setUnitCost(p.getCostPrice());
            order.addItem(item);
            total = total.add(item.lineTotal());
            totalCost = totalCost.add(p.getCostPrice().multiply(BigDecimal.valueOf(q)));
        }
        order.setTotalAmount(total);
        order.setTotalCost(totalCost);
        order.setStatus(OrderStatus.AWAITING_PAYMENT);
        order.setPaymentMethod(PaymentMethod.FAST);
        order.setClientIp(network);
        order.setPaymentDueAt(now.plus(properties.paymentExpiry()));
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        order.setOrderNumber(numbers.next(now.atZone(ZoneOffset.UTC).getYear()));
        record(order, OrderStatus.AWAITING_PAYMENT, userId, "Order placed");

        // Rule 10: remember the shipment preference of whoever is logged in.
        if (user != null) {
            user.setPreferredShipmentMethod(req.shipmentMethod());
            if (req.shipmentMethod() == ShipmentMethod.PARCEL_LOCKER) {
                user.setLastParcelLockerCode(order.getParcelLockerCode());
            }
        }
        OrderDto placed = OrderDto.from(orders.saveAndFlush(order), false);
        if (ip != null) { // not for the mock orders of the seeder
            events.publishEvent(new OrderPlaced(email, placed));
        }
        return placed;
    }

    /** Order tracking for guests: needs the order number and the email; a mismatch is a plain 404. */
    @Transactional(readOnly = true)
    public TrackingDto track(String number, String email) {
        return orders.findByOrderNumberAndContactEmailIgnoreCase(number.trim().toUpperCase(Locale.ROOT), email.trim())
                .map(TrackingDto::from)
                .orElseThrow(() -> new NotFoundException("Order not found"));
    }

    @Transactional(readOnly = true)
    public List<OrderDto> myOrders(long userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(o -> OrderDto.from(o, false)).toList();
    }

    /** The customer confirms delivery: SHIPPED -> DELIVERED, own orders only (others look like 404). */
    public OrderDto confirmDelivery(long userId, long orderId) {
        Order o = lock(orderId);
        if (o.getUser() == null || !o.getUser().getId().equals(userId)) {
            throw new NotFoundException("Order not found");
        }
        requireStatus(o, OrderStatus.DELIVERED, OrderStatus.SHIPPED);
        move(o, OrderStatus.DELIVERED, userId, "Delivery confirmed by customer");
        orders.flush();
        return OrderDto.from(o, false);
    }

    // ================= staff: read =================

    @Transactional(readOnly = true)
    public Page<OrderSummaryDto> list(OrderGroup group, OrderStatus status, String q, Pageable pageable) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (group != null) {
                List<OrderStatus> statuses = java.util.Arrays.stream(OrderStatus.values())
                        .filter(s -> s.group() == group).toList();
                ps.add(root.get("status").in(statuses));
            }
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("orderNumber")), like),
                        cb.like(cb.lower(root.get("contactEmail")), like),
                        cb.like(cb.lower(cb.concat(cb.concat(root.get("contactFirstName"), " "),
                                root.get("contactLastName"))), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return orders.findAll(spec, pageable).map(OrderSummaryDto::from);
    }

    @Transactional(readOnly = true)
    public OrderDto get(long id) {
        return view(orders.findById(id).orElseThrow(() -> new NotFoundException("Order not found")));
    }

    // ================= staff: payment, status, shipment, contact =================

    /** Rule 6: AWAITING_PAYMENT -> IN_REALIZATION, sets paid_at. */
    public OrderDto markPaid(long id, long actorId, String note) {
        Order o = lock(id);
        requireStatus(o, OrderStatus.IN_REALIZATION, OrderStatus.AWAITING_PAYMENT);
        o.setPaidAt(clock.instant());
        move(o, OrderStatus.IN_REALIZATION, actorId, blankToNull(note) == null ? "Payment confirmed" : note.trim());
        return view(o);
    }

    /** Rule 5: IN_REALIZATION -> AWAITING_COURIER -> SHIPPED (needs tracking number) -> DELIVERED. */
    public OrderDto changeStatus(long id, long actorId, OrderStatus target, String note) {
        Order o = lock(id);
        boolean allowed = switch (o.getStatus()) {
            case IN_REALIZATION -> target == OrderStatus.AWAITING_COURIER;
            case AWAITING_COURIER -> target == OrderStatus.SHIPPED;
            case SHIPPED -> target == OrderStatus.DELIVERED;
            case RETURN_CREATED -> target == OrderStatus.RETURN_IN_TRANSIT;
            default -> false;
        };
        if (!allowed) {
            throw invalidTransition(o.getStatus(), target);
        }
        if (target == OrderStatus.SHIPPED && blankToNull(o.getTrackingNumber()) == null) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "A tracking number is required before the order can be marked as shipped");
        }
        move(o, target, actorId, blankToNull(note));
        return view(o);
    }

    /** Adds or corrects the carrier and the tracking number; not after DELIVERED or any cancellation step. */
    public OrderDto setShipment(long id, long actorId, String carrier, String trackingNumber) {
        Order o = lock(id);
        if (o.getStatus() == OrderStatus.DELIVERED || OrderStatus.CANCELLATION_STATUSES.contains(o.getStatus())) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "Shipment details cannot be changed in status " + o.getStatus());
        }
        o.setCarrier(carrier.trim());
        o.setTrackingNumber(trackingNumber.trim());
        annotate(o, actorId, "Shipment set: %s %s".formatted(o.getCarrier(), o.getTrackingNumber()));
        return view(o);
    }

    /** Corrects contact/address/locker of an order that has not been shipped yet. */
    public OrderDto correctContact(long id, long actorId, OrderRequests.ContactCorrection req) {
        Order o = lock(id);
        if (!Set.of(OrderStatus.AWAITING_PAYMENT, OrderStatus.IN_REALIZATION, OrderStatus.AWAITING_COURIER)
                .contains(o.getStatus())) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "Contact details can only be corrected before the order is shipped");
        }
        String before = delivery(o);
        ContactDto c = req.contact();
        String newEmail = c.email().trim().toLowerCase(Locale.ROOT);
        if (!newEmail.equals(o.getContactEmail())) {
            requireEmailNotOfAnotherAccount(newEmail, o.getUser() == null ? null : o.getUser().getId());
        }
        o.setContactFirstName(c.firstName().trim());
        o.setContactLastName(c.lastName().trim());
        o.setContactEmail(c.email().trim().toLowerCase(Locale.ROOT));
        o.setContactPhone(c.phone() == null ? "" : c.phone().trim());
        if (o.getShipmentMethod() == ShipmentMethod.COURIER && req.address() != null) {
            setAddress(o, req.address());
        }
        if (o.getShipmentMethod() == ShipmentMethod.PARCEL_LOCKER && blankToNull(req.parcelLockerCode()) != null) {
            o.setParcelLockerCode(req.parcelLockerCode().trim());
        }
        annotate(o, actorId, "Contact details corrected");
        audit.record(actorId, "ORDER_CONTACT_CHANGED", "ORDER", id, before + " -> " + delivery(o));
        return view(o);
    }

    // ================= staff: cancellation (rule 5a) =================

    /**
     * Unpaid: CANCELLED, stock back. Paid, not shipped: CANCELLED_AWAITING_REFUND, stock back.
     * Shipped: RETURN_IN_TRANSIT, stock stays until the return is received. Anything else: 409.
     */
    public OrderDto cancel(long id, long actorId, String reason) {
        Order o = lock(id);
        OrderStatus from = o.getStatus();
        OrderStatus target = switch (from) {
            case AWAITING_PAYMENT -> OrderStatus.CANCELLED;
            case IN_REALIZATION, AWAITING_COURIER -> OrderStatus.CANCELLED_AWAITING_REFUND;
            case SHIPPED -> OrderStatus.RETURN_IN_TRANSIT;
            default -> throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "An order in status " + from + " cannot be cancelled");
        };
        cancel(o, target, actorId, reason);
        return view(o);
    }

    /** The buyer cancels their own order; someone else's looks like 404. */
    public OrderDto cancelOwn(long userId, long id) {
        Order o = lock(id);
        if (o.getUser() == null || !o.getUser().getId().equals(userId)) {
            throw new NotFoundException("Order not found");
        }
        cancelByBuyer(o, userId);
        return OrderDto.from(o, false);
    }

    /** A guest proves the order is theirs the same way as for tracking. Orders of an account need a login. */
    public TrackingDto cancelAsGuest(String number, String email) {
        Order o = orders.findIdByNumberAndEmail(number.trim().toUpperCase(Locale.ROOT), email.trim())
                .map(this::lock)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        if (o.getUser() != null) {
            throw new ConflictException("LOGIN_REQUIRED", "This order belongs to an account; log in to cancel it");
        }
        cancelByBuyer(o, null);
        return TrackingDto.from(o);
    }

    /** The buyer returns their own delivered order. */
    public OrderDto returnOwn(long userId, long id) {
        Order o = lock(id);
        if (o.getUser() == null || !o.getUser().getId().equals(userId)) {
            throw new NotFoundException("Order not found");
        }
        startReturn(o, userId);
        return OrderDto.from(o, false);
    }

    public TrackingDto returnAsGuest(String number, String email) {
        Order o = orders.findIdByNumberAndEmail(number.trim().toUpperCase(Locale.ROOT), email.trim())
                .map(this::lock)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        if (o.getUser() != null) {
            throw new ConflictException("LOGIN_REQUIRED", "This order belongs to an account; log in to return it");
        }
        startReturn(o, null);
        return TrackingDto.from(o);
    }

    /**
     * DELIVERED -> RETURN_CREATED with a new return tracking number, within 14 days of delivery. From there the
     * steps are those of a cancelled shipped order: received and inspected, then refunded.
     */
    private void startReturn(Order o, Long actorId) {
        requireStatus(o, OrderStatus.RETURN_CREATED, OrderStatus.DELIVERED);
        if (o.returnDeadline() == null || clock.instant().isAfter(o.returnDeadline())) {
            throw new ConflictException("RETURN_PERIOD_OVER", "The " + Order.RETURN_PERIOD.toDays()
                    + " days for returning this order are over; please contact the store");
        }
        // the shop's own reference: there is no carrier integration
        o.setReturnTrackingNumber(randomNumber("RET-"));
        o.setCancellationReason("Returned by the customer");
        o.setCancelledAt(clock.instant());
        move(o, OrderStatus.RETURN_CREATED, actorId, "Returned by the customer"); // stock comes back after inspection
    }

    /** TESTING ONLY, see {@link TestStepController}. */
    public OrderDto testAdvanceOwn(long userId, long id) {
        Order o = lock(id);
        if (o.getUser() == null || !o.getUser().getId().equals(userId)) {
            throw new NotFoundException("Order not found");
        }
        testAdvance(o, userId);
        return OrderDto.from(o, false);
    }

    /** TESTING ONLY, see {@link TestStepController}. */
    public TrackingDto testAdvanceAsGuest(String number, String email) {
        Order o = orders.findIdByNumberAndEmail(number.trim().toUpperCase(Locale.ROOT), email.trim())
                .map(this::lock)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        if (o.getUser() != null) {
            throw new ConflictException("LOGIN_REQUIRED", "This order belongs to an account; log in to change it");
        }
        testAdvance(o, null);
        return TrackingDto.from(o);
    }

    /**
     * Awaiting payment -> paid -> shipped (with a made-up tracking number) -> delivered. A return: created -> shipped
     * -> received (everything back in stock) -> refund sent (the full amount).
     */
    private void testAdvance(Order o, Long actorId) {
        switch (o.getStatus()) {
            case AWAITING_PAYMENT -> {
                o.setPaidAt(clock.instant());
                move(o, OrderStatus.IN_REALIZATION, actorId, "TEST: payment confirmed");
            }
            case IN_REALIZATION, AWAITING_COURIER -> {
                if (o.getStatus() == OrderStatus.IN_REALIZATION) {
                    move(o, OrderStatus.AWAITING_COURIER, actorId, "TEST: packed");
                }
                if (blankToNull(o.getTrackingNumber()) == null) {
                    o.setCarrier("Test carrier");
                    o.setTrackingNumber(randomNumber("TEST-"));
                }
                move(o, OrderStatus.SHIPPED, actorId, "TEST: shipped");
            }
            case SHIPPED -> move(o, OrderStatus.DELIVERED, actorId, "TEST: received");
            case RETURN_CREATED -> move(o, OrderStatus.RETURN_IN_TRANSIT, actorId, "TEST: return shipped");
            case RETURN_IN_TRANSIT -> receive(o, actorId, null, "TEST");
            case RETURN_RECEIVED, CANCELLED_AWAITING_REFUND -> refund(o, actorId, null, randomNumber("TEST-"));
            default -> throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "There is no next step for status " + o.getStatus());
        }
    }

    private String randomNumber(String prefix) {
        StringBuilder number = new StringBuilder(prefix);
        random.ints(10, 0, RETURN_ALPHABET.length()).forEach(i -> number.append(RETURN_ALPHABET.charAt(i)));
        return number.toString();
    }

    /** Only before shipping: unpaid orders are cancelled at once, paid ones wait for the refund. */
    private void cancelByBuyer(Order o, Long actorId) {
        // With a tracking number the parcel is registered with the courier and counts as being sent.
        if (o.getTrackingNumber() != null) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "This order is already being shipped and can no longer be cancelled");
        }
        OrderStatus target = switch (o.getStatus()) {
            case AWAITING_PAYMENT -> OrderStatus.CANCELLED;
            case IN_REALIZATION, AWAITING_COURIER -> OrderStatus.CANCELLED_AWAITING_REFUND;
            default -> throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "This order can no longer be cancelled; please contact the store");
        };
        cancel(o, target, actorId, "Requested by the customer");
    }

    /**
     * Cancels the order if it is still unpaid after its deadline; returns whether it did. The row lock and the
     * re-check make this safe against an employee confirming the payment at the same moment.
     */
    public boolean expireIfUnpaid(long id) {
        Order o = lock(id);
        if (o.getStatus() != OrderStatus.AWAITING_PAYMENT || o.getPaymentDueAt() == null
                || o.getPaymentDueAt().isAfter(clock.instant())) {
            return false;
        }
        cancel(o, OrderStatus.CANCELLED, null, "No payment received in time");
        return true;
    }

    /** The caller has locked the order and checked the transition. actorId null = the system. */
    private void cancel(Order o, OrderStatus target, Long actorId, String reason) {
        OrderStatus from = o.getStatus();
        Instant now = clock.instant();
        o.setCancellationReason(reason.trim());
        o.setCancelledAt(now);
        if (from != OrderStatus.SHIPPED) {
            // Goods are still in the store: return the full quantities now (once, guarded by the status above).
            restock(o, null, actorId, "Order cancelled: stock returned");
        }
        move(o, target, actorId, "Cancelled: " + reason.trim());
    }

    public OrderDto setReturnTracking(long id, long actorId, String returnTrackingNumber) {
        Order o = lock(id);
        if (o.getStatus() != OrderStatus.RETURN_CREATED) {
            requireStatus(o, o.getStatus(), OrderStatus.RETURN_IN_TRANSIT);
        }
        o.setReturnTrackingNumber(returnTrackingNumber.trim());
        annotate(o, actorId, "Return tracking number: " + o.getReturnTrackingNumber());
        return view(o);
    }

    /**
     * "Received and inspected": adds back only the restockable quantity per item (0..quantity, missing = full
     * quantity), then moves to RETURN_RECEIVED (returned by the buyer) or CANCELLED_AWAITING_REFUND (cancelled after
     * shipping). Only possible from RETURN_IN_TRANSIT, so once.
     */
    public OrderDto receiveReturn(long id, long actorId, List<OrderRequests.ReturnItem> items, String note) {
        Order o = lock(id);
        receive(o, actorId, items, note);
        return view(o);
    }

    private void receive(Order o, Long actorId, List<OrderRequests.ReturnItem> items, String note) {
        OrderStatus next = o.wasDelivered() ? OrderStatus.RETURN_RECEIVED : OrderStatus.CANCELLED_AWAITING_REFUND;
        requireStatus(o, next, OrderStatus.RETURN_IN_TRANSIT);
        Map<Long, Integer> restockable = new HashMap<>();
        Map<Long, OrderItem> byId = new HashMap<>();
        o.getItems().forEach(i -> byId.put(i.getId(), i));
        if (items != null) {
            for (OrderRequests.ReturnItem r : items) {
                OrderItem item = byId.get(r.orderItemId());
                if (item == null) {
                    throw new BadRequestException("Order item " + r.orderItemId() + " is not part of this order");
                }
                if (r.restockQuantity() > item.getQuantity()) {
                    throw new BadRequestException("Restock quantity of \"%s\" cannot exceed %d"
                            .formatted(item.getProductName(), item.getQuantity()));
                }
                if (restockable.put(r.orderItemId(), r.restockQuantity()) != null) {
                    throw new BadRequestException("Order item " + r.orderItemId() + " is listed twice");
                }
            }
        }
        Instant now = clock.instant();
        o.setReturnReceivedAt(now);
        o.getItems().forEach(i -> i.setReturnedQuantity(i.getQuantity()));
        restock(o, restockable, actorId, "Return received and inspected");
        String text = "Return received and inspected" + (blankToNull(note) == null ? "" : ": " + note.trim());
        move(o, next, actorId, text);
    }

    /** Rule 6: manual refund confirmation. CANCELLED_AWAITING_REFUND -> CANCELLED, RETURN_RECEIVED -> REFUNDED. */
    public OrderDto refund(long id, long actorId, BigDecimal amount, String reference) {
        Order o = lock(id);
        refund(o, actorId, amount, reference);
        return view(o);
    }

    private void refund(Order o, Long actorId, BigDecimal amount, String reference) {
        boolean returned = o.getStatus() == OrderStatus.RETURN_RECEIVED;
        OrderStatus next = returned ? OrderStatus.REFUNDED : OrderStatus.CANCELLED;
        requireStatus(o, next, returned ? OrderStatus.RETURN_RECEIVED : OrderStatus.CANCELLED_AWAITING_REFUND);
        BigDecimal value = amount == null ? o.getTotalAmount() : amount;
        if (value.signum() <= 0 || value.compareTo(o.getTotalAmount()) > 0) {
            throw new BadRequestException("Refund amount must be above 0 and at most " + o.getTotalAmount());
        }
        o.setRefundAmount(value.setScale(2, java.math.RoundingMode.HALF_UP));
        o.setRefundReference(reference.trim());
        o.setRefundedAt(clock.instant());
        move(o, next, actorId, "Refund sent: " + o.getRefundAmount() + " (" + o.getRefundReference() + ")");
    }

    // ================= internals =================

    /**
     * Adds stock back in product-id order (same lock order as placing orders). quantities: order item id ->
     * quantity; null or a missing id means the full item quantity. Logs a stock_deliveries row per product.
     * A PHASING_OUT product that became INACTIVE by selling out goes back to PHASING_OUT.
     */
    private void restock(Order o, Map<Long, Integer> quantities, Long actorId, String note) {
        User actor = actorId == null ? null : users.getReferenceById(actorId);
        Instant now = clock.instant();
        List<OrderItem> sorted = o.getItems().stream()
                .sorted(Comparator.comparing((OrderItem i) -> i.getProduct().getId()).thenComparing(OrderItem::getId))
                .toList();
        for (OrderItem item : sorted) {
            int q = quantities == null ? item.getQuantity()
                    : quantities.getOrDefault(item.getId(), item.getQuantity());
            item.setRestockedQuantity(q);
            if (q > 0) {
                products.incrementStock(item.getProduct().getId(), q);
                products.reactivateIfAutoDeactivated(item.getProduct().getId());
                StockDelivery d = new StockDelivery();
                d.setProduct(item.getProduct());
                d.setQuantity(q);
                d.setSource(StockSource.RETURN);
                d.setOrder(o);
                d.setNote(note + " (" + o.getOrderNumber() + ")");
                d.setCreatedBy(actor);
                d.setCreatedAt(now);
                deliveries.save(d);
            }
        }
    }

    private Order lock(long id) {
        return orders.findForUpdate(id).orElseThrow(() -> new NotFoundException("Order not found"));
    }

    private OrderDto view(Order o) {
        orders.flush();
        return OrderDto.from(o, true);
    }

    private void requireStatus(Order o, OrderStatus target, OrderStatus required) {
        if (o.getStatus() != required) {
            throw invalidTransition(o.getStatus(), target);
        }
    }

    private static ConflictException invalidTransition(OrderStatus from, OrderStatus to) {
        return new ConflictException("INVALID_STATUS_TRANSITION", "Cannot change status from %s to %s".formatted(from, to));
    }

    private void move(Order o, OrderStatus to, Long actorId, String note) {
        o.setClientIp(null); // only unpaid orders keep it, and no order becomes unpaid again
        o.setStatus(to);
        record(o, to, actorId, note);
        if (to == OrderStatus.SHIPPED) {
            events.publishEvent(new OrderShipped(o.getContactEmail(), o.getOrderNumber(), o.getCarrier(),
                    o.getTrackingNumber()));
        }
    }

    /** A history row without a status change, so corrections are attributed to a person. */
    private void annotate(Order o, long actorId, String note) {
        record(o, o.getStatus(), actorId, note);
    }

    private void record(Order o, OrderStatus status, Long actorId, String note) {
        Instant now = clock.instant();
        OrderStatusHistory h = new OrderStatusHistory();
        h.setStatus(status);
        h.setChangedAt(now);
        h.setChangedBy(actorId == null ? null : users.getReferenceById(actorId));
        h.setNote(note);
        o.addHistory(h);
        o.setUpdatedAt(now);
    }

    private static void validateShipment(ShipmentMethod method, String locker, AddressInput address) {
        if (method == ShipmentMethod.COURIER && address == null) {
            throw new BadRequestException("An address is required for courier delivery");
        }
        if (method == ShipmentMethod.PARCEL_LOCKER && blankToNull(locker) == null) {
            throw new BadRequestException("A parcel locker code is required");
        }
    }

    private static void applyShipment(Order o, ShipmentMethod method, String locker, AddressInput address) {
        o.setShipmentMethod(method);
        if (method == ShipmentMethod.COURIER) {
            setAddress(o, address);
        }
        if (method == ShipmentMethod.PARCEL_LOCKER) {
            o.setParcelLockerCode(locker.trim());
        }
    }

    private static void setAddress(Order o, AddressInput a) {
        o.setShipStreet(a.street().trim());
        o.setShipCity(a.city().trim());
        o.setShipPostalCode(a.postalCode().trim());
        o.setShipCountry(a.country().trim());
    }

    private void requireEmailNotOfAnotherAccount(String email, Long ownerId) {
        // an unconfirmed registration does not own the address yet
        if (users.findByEmail(email).filter(u -> u.isEmailVerified() && !u.getId().equals(ownerId)).isPresent()) {
            throw new ConflictException("EMAIL_TAKEN", "This email is already used by an account. "
                    + "Log in to that account or use a different email");
        }
    }

    /**
     * Unpaid orders hold stock, so they are limited: guests per email and per visitor address, accounts per user,
     * so one person can have both at once. Reserved pieces are limited per account, and per address over all orders. ip is null for orders
     * that did not come through the site (the seeder). The advisory locks last until commit, so parallel requests
     * are counted one by one; address first, then email or user, so two requests cannot deadlock.
     */
    private void requireWithinUnpaidLimits(Long userId, String email, String ip, int pieces) {
        OrderLimits max = limits.get();
        if (ip != null) {
            advisoryLock(1, ip);
        }
        OrderStatus unpaid = OrderStatus.AWAITING_PAYMENT;
        if (userId != null) {
            advisoryLock(3, userId.toString());
            if (orders.countByUserIdAndStatus(userId, unpaid) >= max.maxUnpaidPerUser()) {
                throw tooManyUnpaid(max.maxUnpaidPerUser(), "on your account");
            }
            if (orders.reservedPiecesOfUser(userId) + pieces > max.maxReservedPiecesPerUser()) {
                throw new ConflictException("TOO_MANY_RESERVED_PIECES", "Unpaid orders on your account can hold at most "
                        + max.maxReservedPiecesPerUser() + " pieces; order fewer or pay for an earlier order first");
            }
        } else {
            advisoryLock(2, email);
            if (orders.countByUserIsNullAndContactEmailAndStatus(email, unpaid) >= max.maxUnpaidPerEmail()) {
                throw tooManyUnpaid(max.maxUnpaidPerEmail(), "for this email");
            }
            if (ip != null && orders.countByUserIsNullAndClientIpAndStatus(ip, unpaid) >= max.maxUnpaidPerIp()) {
                throw tooManyUnpaid(max.maxUnpaidPerIp(), "from your network");
            }
        }
        if (ip != null && orders.reservedPieces(ip) + pieces > max.maxReservedPiecesPerIp()) {
            throw new ConflictException("TOO_MANY_RESERVED_PIECES", "Unpaid orders from your network can hold at most "
                    + max.maxReservedPiecesPerIp() + " pieces; order fewer or pay for an earlier order first");
        }
    }

    private static ConflictException tooManyUnpaid(int max, String where) {
        return new ConflictException("TOO_MANY_UNPAID_ORDERS",
                "There are already " + max + " unpaid orders " + where + "; please pay for one first");
    }

    private void advisoryLock(int space, String key) {
        em.createNativeQuery("select 1 from pg_advisory_xact_lock(:space, hashtext(:key))")
                .setParameter("space", space).setParameter("key", key).getSingleResult();
    }

    /** Contact and destination, for the audit log. */
    private static String delivery(Order o) {
        return Stream.of(o.getContactFirstName() + " " + o.getContactLastName(), o.getContactEmail(),
                        o.getContactPhone(), o.getShipStreet(), o.getShipPostalCode(), o.getShipCity(),
                        o.getShipCountry(), o.getParcelLockerCode())
                .filter(s -> blankToNull(s) != null).collect(Collectors.joining(", "));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
