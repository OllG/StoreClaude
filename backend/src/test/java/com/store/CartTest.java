package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.store.product.Product;
import com.store.product.ProductStatus;
import com.store.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

class CartTest extends AbstractOrderTest {

    private void save(String me, String items) throws Exception {
        mvc.perform(put("/api/me/cart").header("Authorization", me).contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[" + items + "]}")).andExpect(status().isNoContent());
    }

    private static String item(Product p, int quantity) {
        return "{\"productId\":%d,\"quantity\":%d}".formatted(p.getId(), quantity);
    }

    @Test
    void theCartIsRememberedPerAccount() throws Exception {
        Product a = createProduct(unique("A"), "10.00", 5);
        Product b = createProduct(unique("B"), "20.00", 5);
        String me = bearer(Role.CUSTOMER);
        String other = bearer(Role.CUSTOMER);
        assertThat(call(get("/api/me/cart"), me, null, 200)).isEmpty();
        // unknown products are skipped, the order of the rows is kept
        save(me, item(b, 2) + "," + item(a, 1) + ",{\"productId\":999999999,\"quantity\":1}");
        JsonNode cart = call(get("/api/me/cart"), me, null, 200);
        assertThat(cart).hasSize(2);
        assertThat(cart.get(0).get("product").get("id").asLong()).isEqualTo(b.getId());
        assertThat(cart.get(0).get("product").get("price").asDouble()).isEqualTo(20.0);
        assertThat(cart.get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(call(get("/api/me/cart"), other, null, 200)).isEmpty();

        Product hidden = productRepository.findById(b.getId()).orElseThrow();
        hidden.setStatus(ProductStatus.INACTIVE);
        productRepository.saveAndFlush(hidden);
        assertThat(call(get("/api/me/cart"), me, null, 200)).hasSize(1);
        call(put("/api/me/cart"), me, "{\"items\":[" + item(a, 11) + "]}", 400);
        save(me, "");
        assertThat(call(get("/api/me/cart"), me, null, 200)).isEmpty();
    }
}
