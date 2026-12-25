package com.store.product;

import com.store.common.AuthPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Every category, also those without a product; the shop lists only categories with a visible product. */
@RestController
@RequestMapping("/api/admin/categories")
@PreAuthorize("hasRole('MANAGER')")
public class CategoryController {

    public record CategoryDto(Long id, String name, long productCount) {
    }

    public record Name(@NotBlank @Size(max = 100) String name) {
    }

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<CategoryDto> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto create(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody Name req) {
        return service.create(req.name(), me.id());
    }

    @PutMapping("/{id}")
    public CategoryDto rename(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                              @Valid @RequestBody Name req) {
        return service.rename(id, req.name(), me.id());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        service.delete(id, me.id());
    }
}
