package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.common.ContactDto;
import com.store.order.OrderRequests;
import com.store.order.OrderService;
import com.store.product.Product;
import com.store.user.Role;
import com.store.user.ShipmentMethod;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OrderMailTest extends AbstractOrderTest {

    @Autowired RecordingMailSender mail;
    @Autowired OrderService orders;

    private List<MimeMessage> to(String email) {
        return mail.sent.stream().filter(m -> {
            try {
                return m.getRecipients(Message.RecipientType.TO)[0].toString().equals(email);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
    }

    /** Sending happens on another thread. */
    private MimeMessage await(String email) throws Exception {
        for (int i = 0; i < 100 && to(email).isEmpty(); i++) {
            Thread.sleep(50);
        }
        assertThat(to(email)).hasSize(1);
        return to(email).getFirst();
    }

    @Test
    void shippingByStaffMailsTheCarriersTrackingNumberNotTheOrderNumber() throws Exception {
        Product p = createProduct(unique("Sent"), "10.00", 5);
        String email = unique("sent") + "@test.local";
        var order = place(null, courierBody(email, p.getId(), 1));
        await(email);
        ship(bearer(Role.EMPLOYEE), order.get("id").asLong());
        for (int i = 0; i < 100 && to(email).size() < 2; i++) {
            Thread.sleep(50);
        }
        MimeMessage message = to(email).getLast();
        String text = (String) message.getContent();
        assertThat(message.getSubject()).isEqualTo("Your parcel has been shipped");
        String tracking = orders.get(order.get("id").asLong()).trackingNumber();
        assertThat(text).contains(tracking).doesNotContain(order.get("orderNumber").asString());
    }

    @Test
    void anOrderIsConfirmedByEmailWithoutAnythingTheCustomerTyped() throws Exception {
        Product p = createProduct(unique("Mail"), "12.50", 5);
        String email = unique("mail") + "@test.local";
        var order = place(null, courierBody(email, p.getId(), 2));

        MimeMessage message = await(email);
        assertThat(message.getSubject()).isEqualTo("Your order " + order.get("orderNumber").asString());
        assertThat((String) message.getContent())
                .contains(order.get("orderNumber").asString(), "2 x " + p.getName(), "25.00 PLN", "/track")
                .doesNotContain("Gina", "Floria");
    }

    @Test
    void aRejectedRegistrationSendsNothing() throws Exception {
        String email = unique("reg") + "@test.local";
        String body = "{\"firstName\":\"Zenobia\",\"lastName\":\"B\",\"email\":\"%s\",\"phone\":\"1\",\"password\":\"Passw0rd-ok\"}"
                .formatted(email);
        call(post("/api/auth/register"), null, body, 201);
        MimeMessage message = await(email);
        assertThat(message.getSubject()).startsWith("Confirm your email");
        assertThat((String) message.getContent()).contains("/confirm-email#token=").doesNotContain("Zenobia", "Passw0rd-ok");

        call(post("/api/auth/register"), null, body, 409);
        Thread.sleep(500);
        assertThat(to(email)).hasSize(1);
    }

    @Test
    void rejectedAndSeededOrdersSendNothing() throws Exception {
        Product p = createProduct(unique("NoMail"), "10.00", 1);
        String rejected = unique("rejected") + "@test.local";
        call(post("/api/orders"), null, courierBody(rejected, p.getId(), 2), 409);
        String seeded = unique("seeded") + "@test.local";
        orders.place(new OrderRequests.Place(List.of(new OrderRequests.Item(p.getId(), 1)),
                new ContactDto("A", "B", seeded, "1"), ShipmentMethod.STORE_PICKUP, null, null), null, null);
        Thread.sleep(500);

        assertThat(to(rejected)).isEmpty();
        assertThat(to(seeded)).isEmpty();
    }
}
