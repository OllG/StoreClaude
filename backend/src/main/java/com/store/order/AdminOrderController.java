package com.store.order;

import com.store.common.AuthPrincipal;
import com.store.common.PageDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Staff order handling (EMPLOYEE and above). */
@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasRole('EMPLOYEE')")
public class AdminOrderController {

    private final OrderService orders;

    public AdminOrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public PageDto<OrderSummaryDto> list(@RequestParam(required = false) OrderGroup group,
                                         @RequestParam(required = false) OrderStatus status,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return PageDto.of(orders.list(group, status, q,
                PageDto.pageable(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))));
    }

    @GetMapping("/{id}")
    public OrderDto get(@PathVariable long id) {
        return orders.get(id);
    }

    @PostMapping("/{id}/mark-paid")
    public OrderDto markPaid(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                             @Valid @RequestBody(required = false) OrderRequests.Note req) {
        return orders.markPaid(id, me.id(), req == null ? null : req.note());
    }

    @PatchMapping("/{id}/status")
    public OrderDto status(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                           @Valid @RequestBody OrderRequests.StatusChange req) {
        return orders.changeStatus(id, me.id(), req.status(), req.note());
    }

    @PatchMapping("/{id}/shipment")
    public OrderDto shipment(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                             @Valid @RequestBody OrderRequests.Shipment req) {
        return orders.setShipment(id, me.id(), req.carrier(), req.trackingNumber());
    }

    @PatchMapping("/{id}/contact")
    public OrderDto contact(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                            @Valid @RequestBody OrderRequests.ContactCorrection req) {
        return orders.correctContact(id, me.id(), req);
    }

    @PostMapping("/{id}/cancel")
    public OrderDto cancel(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                           @Valid @RequestBody OrderRequests.Cancel req) {
        return orders.cancel(id, me.id(), req.reason());
    }

    @PatchMapping("/{id}/return-shipment")
    public OrderDto returnShipment(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                   @Valid @RequestBody OrderRequests.ReturnShipment req) {
        return orders.setReturnTracking(id, me.id(), req.returnTrackingNumber());
    }

    @PostMapping("/{id}/return-received")
    public OrderDto returnReceived(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                   @Valid @RequestBody(required = false) OrderRequests.ReturnReceived req) {
        return orders.receiveReturn(id, me.id(), req == null ? null : req.items(), req == null ? null : req.note());
    }

    @PostMapping("/{id}/refund")
    public OrderDto refund(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                           @Valid @RequestBody OrderRequests.Refund req) {
        return orders.refund(id, me.id(), req.amount(), req.reference());
    }
}
