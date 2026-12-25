package com.store;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.store.product.Product;
import com.store.product.StockDeliveryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** Helpers for order tests: each test creates its own products and users, so tests stay independent. */
abstract class AbstractOrderTest extends AbstractIntegrationTest {

    @Autowired protected StockDeliveryRepository deliveries;

    protected static final String ADDRESS =
            "{\"street\":\"Floriańska 1\",\"city\":\"Kraków\",\"postalCode\":\"31-021\",\"country\":\"Poland\"}";

    protected String contact(String email) {
        return "{\"firstName\":\"Gina\",\"lastName\":\"Guest\",\"email\":\"%s\",\"phone\":\"500\"}".formatted(email);
    }

    /** A courier order body for the given (productId, quantity) pairs. */
    protected String courierBody(String email, long... productAndQty) {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < productAndQty.length; i += 2) {
            if (i > 0) {
                items.append(',');
            }
            items.append("{\"productId\":%d,\"quantity\":%d}".formatted(productAndQty[i], productAndQty[i + 1]));
        }
        return "{\"items\":[%s],\"contact\":%s,\"paymentMethod\":\"BANK_TRANSFER\",\"shipmentMethod\":\"COURIER\",\"address\":%s}"
                .formatted(items, contact(email), ADDRESS);
    }

    protected JsonNode call(MockHttpServletRequestBuilder b, String auth, String body, int expected) throws Exception {
        if (auth != null) {
            b.header("Authorization", auth);
        }
        if (body != null) {
            b.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String content = mvc.perform(b).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return content.isBlank() ? null : parse(content);
    }

    protected JsonNode place(String auth, String body) throws Exception {
        return call(post("/api/orders"), auth, body, 201);
    }

    /** A guest order of one product; returns the OrderDto. */
    protected JsonNode placeGuest(Product p, int qty) throws Exception {
        return place(null, courierBody(unique("guest") + "@test.local", p.getId(), qty));
    }

    protected JsonNode adminPost(String employee, long orderId, String action, String body, int expected) throws Exception {
        return call(post("/api/admin/orders/" + orderId + "/" + action), employee, body == null ? "{}" : body, expected);
    }

    protected JsonNode adminPatch(String employee, long orderId, String action, String body, int expected) throws Exception {
        return call(patch("/api/admin/orders/" + orderId + "/" + action), employee, body, expected);
    }

    protected JsonNode adminGet(String employee, long orderId) throws Exception {
        return call(get("/api/admin/orders/" + orderId), employee, null, 200);
    }

    protected JsonNode setStatus(String employee, long orderId, String status, int expected) throws Exception {
        return adminPatch(employee, orderId, "status", "{\"status\":\"%s\"}".formatted(status), expected);
    }

    protected JsonNode ship(String employee, long orderId) throws Exception {
        adminPost(employee, orderId, "mark-paid", null, 200);
        setStatus(employee, orderId, "AWAITING_COURIER", 200);
        adminPatch(employee, orderId, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\"TRK-" + orderId + "\"}", 200);
        return setStatus(employee, orderId, "SHIPPED", 200);
    }

    protected int stock(Product p) {
        return productRepository.findById(p.getId()).orElseThrow().getStock();
    }

    protected void assertError(JsonNode body, String code) {
        org.assertj.core.api.Assertions.assertThat(body.get("code").asString()).isEqualTo(code);
    }
}
