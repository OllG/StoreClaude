package com.store.order;

import com.store.common.AuthPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/settings/order-limits")
@PreAuthorize("hasRole('ADMIN')")
public class OrderLimitsController {

    private final OrderLimitsService service;

    public OrderLimitsController(OrderLimitsService service) {
        this.service = service;
    }

    @GetMapping
    public OrderLimits get() {
        return service.get();
    }

    @PutMapping
    public OrderLimits update(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody OrderLimits limits) {
        return service.update(me.id(), limits);
    }
}
