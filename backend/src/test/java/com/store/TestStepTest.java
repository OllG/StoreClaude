package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.product.Product;
import com.store.user.Role;
import com.store.user.User;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@TestPropertySource(properties = "app.testing.order-steps=true")
class TestStepTest extends AbstractOrderTest {

    @Autowired RecordingMailSender mail;

    @Test
    void aBuyerAdvancesAnOrderAndGetsTheTrackingNumberByEmail() throws Exception {
        Product p = createProduct(unique("Step"), "10.00", 5);
        User u = createUser(Role.CUSTOMER);
        String me = bearer(u);
        long id = place(me, courierBody(u.getEmail(), p.getId(), 1)).get("id").asLong();
        call(get("/api/testing"), null, null, 200);
        String url = "/api/me/orders/" + id + "/test-advance";
        call(post(url), bearer(Role.CUSTOMER), null, 404);
        assertThat(call(post(url), me, null, 200).get("status").asString()).isEqualTo("IN_REALIZATION");
        JsonNode shipped = call(post(url), me, null, 200);
        assertThat(shipped.get("status").asString()).isEqualTo("SHIPPED");
        String tracking = shipped.get("trackingNumber").asString();
        assertThat(tracking).startsWith("TEST-");

        boolean sent = false;
        for (int i = 0; i < 100 && !sent; i++) {
            for (MimeMessage m : mail.sent) {
                sent |= m.getSubject().contains("has been shipped") && ((String) m.getContent()).contains(tracking);
            }
            Thread.sleep(50);
        }
        assertThat(sent).isTrue();

        assertThat(call(post(url), me, null, 200).get("status").asString()).isEqualTo("DELIVERED");
        assertError(call(post(url), me, null, 409), "INVALID_STATUS_TRANSITION");

        // the same button takes a return to the end
        call(post("/api/me/orders/" + id + "/return"), me, null, 200);
        assertThat(stock(p)).isEqualTo(4);
        assertThat(call(post(url), me, null, 200).get("status").asString()).isEqualTo("RETURN_IN_TRANSIT");
        assertThat(call(post(url), me, null, 200).get("status").asString()).isEqualTo("RETURN_RECEIVED");
        assertThat(stock(p)).isEqualTo(5);
        JsonNode refunded = call(post(url), me, null, 200);
        assertThat(refunded.get("status").asString()).isEqualTo("REFUNDED");
        assertThat(refunded.get("refundAmount").asDouble()).isEqualTo(10.0);
        assertError(call(post(url), me, null, 409), "INVALID_STATUS_TRANSITION");
    }
}
