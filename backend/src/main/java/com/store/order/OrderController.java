package com.store.order;

import com.store.common.AuthPrincipal;
import com.store.common.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Public checkout and tracking, plus the logged-in customer's own orders. */
@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    /** Works for guests (no token) and logged-in users (the order is then linked to the user). */
    @PostMapping("/orders")
    @PreAuthorize("permitAll()")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto place(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody OrderRequests.Place req,
                          HttpServletRequest http) {
        return orders.place(req, me == null ? null : me.id(), ClientIp.of(http));
    }

    @PostMapping("/orders/track")
    @PreAuthorize("permitAll()")
    public TrackingDto track(@Valid @RequestBody OrderRequests.Track req) {
        return orders.track(req.number(), req.email());
    }

    @PostMapping("/orders/track/cancel")
    @PreAuthorize("permitAll()")
    public TrackingDto cancelAsGuest(@Valid @RequestBody OrderRequests.Track req) {
        return orders.cancelAsGuest(req.number(), req.email());
    }

    @PostMapping("/orders/track/return")
    @PreAuthorize("permitAll()")
    public TrackingDto returnAsGuest(@Valid @RequestBody OrderRequests.Track req) {
        return orders.returnAsGuest(req.number(), req.email());
    }

    @GetMapping("/me/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<OrderDto> myOrders(@AuthenticationPrincipal AuthPrincipal me) {
        return orders.myOrders(me.id());
    }

    @PostMapping("/me/orders/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto cancelOwn(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        return orders.cancelOwn(me.id(), id);
    }

    @PostMapping("/me/orders/{id}/return")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto returnOwn(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        return orders.returnOwn(me.id(), id);
    }

    @PostMapping("/me/orders/{id}/confirm-delivery")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto confirmDelivery(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        return orders.confirmDelivery(me.id(), id);
    }
}
