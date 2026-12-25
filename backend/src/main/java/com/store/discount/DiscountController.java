package com.store.discount;

import com.store.common.AuthPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/discounts")
@PreAuthorize("hasRole('MANAGER')")
public class DiscountController {

    private final DiscountService service;

    public DiscountController(DiscountService service) {
        this.service = service;
    }

    @GetMapping
    public List<DiscountDto> list(@RequestParam(required = false) Long productId,
                                  @RequestParam(defaultValue = "false") boolean activeOnly) {
        return service.list(productId, activeOnly);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DiscountDto create(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody DiscountRequest req) {
        return service.create(req, me.id());
    }

    @PutMapping("/{id}")
    public DiscountDto update(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                              @Valid @RequestBody DiscountRequest req) {
        return service.update(id, req, me.id());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        service.delete(id, me.id());
    }
}
