package com.store.cart;

import com.store.common.AuthPrincipal;
import com.store.product.ProductDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/cart")
@PreAuthorize("hasRole('CUSTOMER')")
public class CartController {

    public record Line(ProductDto product, int quantity) {
    }

    /** At most 10 pieces of one product, as in an order. */
    public record Item(@NotNull Long productId, @Min(1) @Max(10) int quantity) {
    }

    public record Items(@NotNull @Size(max = 100) List<@NotNull @Valid Item> items) {
    }

    private final CartService carts;

    public CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping
    public List<Line> get(@AuthenticationPrincipal AuthPrincipal me) {
        return carts.get(me.id());
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replace(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody Items req) {
        carts.replace(me.id(), req.items());
    }
}
