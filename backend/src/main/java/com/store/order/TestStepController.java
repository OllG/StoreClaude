package com.store.order;

import com.store.common.AuthPrincipal;
import com.store.common.NotFoundException;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * TESTING ONLY: lets buyers move their own order to its next step, without payment or staff.
 * Off unless app.testing.order-steps is set, which only the dev profile does.
 */
@RestController
@RequestMapping("/api")
public class TestStepController {

    private final OrderService orders;
    private final boolean enabled;

    public TestStepController(OrderService orders, @Value("${app.testing.order-steps:false}") boolean enabled) {
        this.orders = orders;
        this.enabled = enabled;
    }

    @GetMapping("/testing")
    @PreAuthorize("permitAll()")
    public Map<String, Boolean> testing() {
        return Map.of("orderSteps", enabled);
    }

    @PostMapping("/me/orders/{id}/test-advance")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto advanceOwn(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        requireEnabled();
        return orders.testAdvanceOwn(me.id(), id);
    }

    @PostMapping("/orders/track/test-advance")
    @PreAuthorize("permitAll()")
    public TrackingDto advanceAsGuest(@Valid @RequestBody OrderRequests.Track req) {
        requireEnabled();
        return orders.testAdvanceAsGuest(req.number(), req.email());
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new NotFoundException("Not found");
        }
    }
}
