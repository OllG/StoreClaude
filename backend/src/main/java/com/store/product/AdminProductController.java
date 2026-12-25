package com.store.product;

import com.store.common.AuthPrincipal;
import com.store.common.PageDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    private final ProductService service;

    public AdminProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasRole('EMPLOYEE')")
    public PageDto<AdminProductDto> list(@RequestParam(required = false) String q,
                                         @RequestParam(required = false) ProductStatus status,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return PageDto.of(service.listAdmin(q, status, PageDto.pageable(page, size, Sort.by("name", "id"))));
    }

    @PostMapping("/{id}/restock")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public AdminProductDto restock(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                   @Valid @RequestBody ProductRequests.Restock req) {
        return service.restock(id, req.quantity(), req.note(), me.id());
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductDto create(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody ProductRequests.Create req) {
        return service.create(req, me.id());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public AdminProductDto update(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                  @Valid @RequestBody ProductRequests.Update req) {
        return service.update(id, req, me.id());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('MANAGER')")
    public AdminProductDto status(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                  @Valid @RequestBody ProductRequests.Status req) {
        return service.changeStatus(id, req.status(), me.id());
    }

    @PatchMapping("/{id}/price")
    @PreAuthorize("hasRole('MANAGER')")
    public AdminProductDto price(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                 @Valid @RequestBody ProductRequests.Price req) {
        return service.changePrice(id, req.regularPrice(), me.id());
    }
}
