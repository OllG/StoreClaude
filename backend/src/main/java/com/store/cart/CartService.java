package com.store.cart;

import com.store.product.Product;
import com.store.product.ProductDto;
import com.store.product.ProductRepository;
import com.store.product.ProductService;
import com.store.product.ProductStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The cart remembered for an account. It reserves nothing: stock and prices are checked when ordering. */
@Service
@Transactional
public class CartService {

    private final JdbcTemplate jdbc;
    private final ProductRepository products;
    private final ProductService productService;

    public CartService(JdbcTemplate jdbc, ProductRepository products, ProductService productService) {
        this.jdbc = jdbc;
        this.products = products;
        this.productService = productService;
    }

    /** Leaves out products that are no longer in the shop. */
    @Transactional(readOnly = true)
    public List<CartController.Line> get(long userId) {
        List<CartController.Item> items = jdbc.query(
                "select product_id, quantity from cart_items where user_id = ? order by position",
                (r, i) -> new CartController.Item(r.getLong(1), r.getInt(2)), userId);
        List<Product> visible = products.findAllById(items.stream().map(CartController.Item::productId).toList())
                .stream().filter(p -> p.getStatus() != ProductStatus.INACTIVE).toList();
        Map<Long, ProductDto> byId = new HashMap<>();
        productService.toDtos(visible).forEach(p -> byId.put(p.id(), p));
        return items.stream().filter(i -> byId.containsKey(i.productId()))
                .map(i -> new CartController.Line(byId.get(i.productId()), i.quantity())).toList();
    }

    /** Replaces the whole cart; unknown products are skipped. */
    public void replace(long userId, List<CartController.Item> items) {
        // two saves of one cart run one after the other
        jdbc.query("select id from users where id = ? for update", rs -> { }, userId);
        jdbc.update("delete from cart_items where user_id = ?", userId);
        for (int position = 0; position < items.size(); position++) {
            CartController.Item i = items.get(position);
            jdbc.update("insert into cart_items (user_id, product_id, quantity, position) "
                    + "select ?, id, ?, ? from products where id = ? "
                    + "on conflict (user_id, product_id) do update set quantity = excluded.quantity",
                    userId, i.quantity(), position, i.productId());
        }
    }
}
