package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.product.Product;
import com.store.user.Role;
import com.store.user.User;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/** Email confirmation, password reset by email, and buyers cancelling their own orders. */
class EmailAccountTest extends AbstractOrderTest {

    @Autowired RecordingMailSender mail;
    @Autowired JdbcTemplate jdbc;

    private List<MimeMessage> to(String email) {
        return mail.sent.stream().filter(m -> {
            try {
                return m.getRecipients(Message.RecipientType.TO)[0].toString().equals(email);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
    }

    /** The token in the n-th email to the address; sending happens on another thread. */
    private String token(String email, int n) throws Exception {
        for (int i = 0; i < 100 && to(email).size() < n; i++) {
            Thread.sleep(50);
        }
        var found = Pattern.compile("#token=([\\w-]+)").matcher((String) to(email).get(n - 1).getContent());
        assertThat(found.find()).isTrue();
        return found.group(1);
    }

    private JsonNode auth(String path, String body, int expected) throws Exception {
        return call(post("/api/auth/" + path), null, body, expected);
    }

    private String register(String email, String password, int expected) throws Exception {
        auth("register", "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"%s\",\"phone\":\"1\",\"password\":\"%s\"}"
                .formatted(email, password), expected);
        return email;
    }

    private JsonNode login(String email, String password, int expected) throws Exception {
        return auth("login", "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password), expected);
    }

    private void expireTokens(String email) {
        jdbc.update("update email_tokens set created_at = now() - interval '2 days', expires_at = now() - interval '1 day' "
                + "where user_id = (select id from users where email = ?)", email);
    }

    @Test
    void aNewAccountWorksOnlyAfterTheEmailedLinkIsUsed() throws Exception {
        String email = register(unique("new").toLowerCase() + "@test.local", "password-one", 201);
        assertError(login(email, "password-one", 403), "EMAIL_NOT_CONFIRMED");
        // until then the address is still free for a guest
        Product p = createProduct(unique("Pending"), "10.00", 5);
        place(null, courierBody(email, p.getId(), 1));

        String token = token(email, 1);
        auth("confirm-email", "{\"token\":\"%s\"}".formatted(token), 204);
        String jwt = login(email, "password-one", 200).get("token").asString();
        call(get("/api/me"), "Bearer " + jwt, null, 200);
        assertError(auth("confirm-email", "{\"token\":\"%s\"}".formatted(token), 400), "INVALID_LINK");
        assertError(call(post("/api/orders"), null, courierBody(email, p.getId(), 1), 409), "EMAIL_TAKEN");
    }

    @Test
    void anExpiredRegistrationCanBeRepeatedButAPendingOneCannot() throws Exception {
        String email = register(unique("stale").toLowerCase() + "@test.local", "first-password", 201);
        register(email, "second-password", 409);
        String old = token(email, 1);
        expireTokens(email);
        assertError(auth("confirm-email", "{\"token\":\"%s\"}".formatted(old), 400), "INVALID_LINK");
        register(email, "second-password", 201);
        auth("confirm-email", "{\"token\":\"%s\"}".formatted(token(email, 2)), 204);
        login(email, "second-password", 200);
        login(email, "first-password", 401);
    }

    @Test
    void resettingThePasswordByEmailWorksOnceAndEndsOldSessions() throws Exception {
        User u = createUser(Role.CUSTOMER);
        String session = bearer(u);
        String body = "{\"email\":\"%s\"}".formatted(u.getEmail());
        auth("forgot-password", body, 204);
        auth("forgot-password", body, 204); // too soon: no second email
        String token = token(u.getEmail(), 1);

        assertError(auth("reset-password", "{\"token\":\"%s\",\"password\":\"short\"}".formatted(token), 400),
                "WEAK_PASSWORD");
        String reset = "{\"token\":\"%s\",\"password\":\"brand-new-password\"}".formatted(token);
        auth("reset-password", reset, 204);
        assertError(auth("reset-password", reset, 400), "INVALID_LINK");
        call(get("/api/me"), session, null, 401);
        login(u.getEmail(), "brand-new-password", 200);
        assertThat(to(u.getEmail())).hasSize(1);
    }

    @Test
    void staffAndUnknownAddressesGetNoResetLink() throws Exception {
        User employee = createUser(Role.EMPLOYEE);
        String unknown = unique("nobody").toLowerCase() + "@test.local";
        auth("forgot-password", "{\"email\":\"%s\"}".formatted(employee.getEmail()), 204);
        auth("forgot-password", "{\"email\":\"%s\"}".formatted(unknown), 204);
        Thread.sleep(500);
        assertThat(to(employee.getEmail())).isEmpty();
        assertThat(to(unknown)).isEmpty();
    }

    @Test
    void anEmailChangeByStaffKillsResetLinksAndTellsTheOldAddress() throws Exception {
        User u = createUser(Role.CUSTOMER);
        auth("forgot-password", "{\"email\":\"%s\"}".formatted(u.getEmail()), 204);
        String token = token(u.getEmail(), 1);
        call(patch("/api/admin/users/" + u.getId() + "/contact"), bearer(Role.EMPLOYEE),
                "{\"email\":\"%s@test.local\"}".formatted(unique("moved")), 200);
        assertError(auth("reset-password", "{\"token\":\"%s\",\"password\":\"brand-new-password\"}".formatted(token), 400),
                "INVALID_LINK");
        // and no new link goes to the new address for a few days
        String moved = userRepository.findById(u.getId()).orElseThrow().getEmail();
        auth("forgot-password", "{\"email\":\"%s\"}".formatted(moved), 204);
        Thread.sleep(500);
        assertThat(to(moved)).isEmpty();
        for (int i = 0; i < 100 && to(u.getEmail()).size() < 2; i++) {
            Thread.sleep(50);
        }
        assertThat(to(u.getEmail()).get(1).getSubject()).isEqualTo("Your email address was changed");
    }

    @Test
    void registrationCannotTakeOverAStaffAccountAndAnUnconfirmedUserCannotBecomeStaff() throws Exception {
        String email = register(unique("pending").toLowerCase() + "@test.local", "first-password", 201);
        long id = userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
        assertError(call(patch("/api/admin/users/" + id + "/role"), bearer(Role.ADMIN), "{\"role\":\"EMPLOYEE\"}", 409),
                "EMAIL_NOT_CONFIRMED");
        User staff = createUser(Role.EMPLOYEE);
        staff.setEmailVerified(false);
        userRepository.saveAndFlush(staff);
        register(staff.getEmail(), "attacker-password", 409);
    }

    @Test
    void oneAddressGetsAtMostTenEmailsADay() throws Exception {
        Product p = createProduct(unique("Flood"), "10.00", 50);
        String email = unique("flood").toLowerCase() + "@test.local";
        String cancel = "{\"number\":\"%s\",\"email\":\"%s\"}";
        for (int i = 0; i < 12; i++) {
            String number = place(null, courierBody(email, p.getId(), 1)).get("orderNumber").asString();
            call(post("/api/orders/track/cancel"), null, cancel.formatted(number, email), 200);
        }
        Thread.sleep(1000);
        assertThat(to(email)).hasSize(10);
    }

    @Test
    void buyersCancelUnpaidAndPaidOrdersButNotShippedOnes() throws Exception {
        Product p = createProduct(unique("Buyer"), "10.00", 20);
        User u = createUser(Role.CUSTOMER);
        String me = bearer(u);
        String employee = bearer(Role.EMPLOYEE);
        long unpaid = place(me, courierBody(u.getEmail(), p.getId(), 2)).get("id").asLong();
        assertError(call(post("/api/me/orders/" + unpaid + "/cancel"), bearer(Role.CUSTOMER), null, 404), "NOT_FOUND");
        assertThat(call(post("/api/me/orders/" + unpaid + "/cancel"), me, null, 200).get("status").asString())
                .isEqualTo("CANCELLED");
        call(post("/api/me/orders/" + unpaid + "/cancel"), me, null, 409);
        assertThat(stock(p)).isEqualTo(20);

        long paid = place(me, courierBody(u.getEmail(), p.getId(), 3)).get("id").asLong();
        adminPost(employee, paid, "mark-paid", null, 200);
        assertThat(call(post("/api/me/orders/" + paid + "/cancel"), me, null, 200).get("status").asString())
                .isEqualTo("CANCELLED_AWAITING_REFUND");
        assertThat(stock(p)).isEqualTo(20);

        // a tracking number means the parcel is being sent, although it is not marked shipped yet
        long packed = place(me, courierBody(u.getEmail(), p.getId(), 1)).get("id").asLong();
        adminPost(employee, packed, "mark-paid", null, 200);
        setStatus(employee, packed, "AWAITING_COURIER", 200);
        adminPatch(employee, packed, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\"T1\"}", 200);
        assertError(call(post("/api/me/orders/" + packed + "/cancel"), me, null, 409), "INVALID_STATUS_TRANSITION");
        adminPost(employee, packed, "cancel", "{\"reason\":\"staff still can\"}", 200);

        long shipped = place(me, courierBody(u.getEmail(), p.getId(), 1)).get("id").asLong();
        ship(employee, shipped);
        assertError(call(post("/api/me/orders/" + shipped + "/cancel"), me, null, 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(p)).isEqualTo(19);
    }

    private void deliver(String employee, long id) throws Exception {
        ship(employee, id);
        setStatus(employee, id, "DELIVERED", 200);
    }

    @Test
    void aDeliveredOrderCanBeReturnedWithin14Days() throws Exception {
        Product p = createProduct(unique("Back"), "10.00", 10);
        User u = createUser(Role.CUSTOMER);
        String me = bearer(u);
        String employee = bearer(Role.EMPLOYEE);
        long id = place(me, courierBody(u.getEmail(), p.getId(), 3)).get("id").asLong();
        assertError(call(post("/api/me/orders/" + id + "/return"), me, null, 409), "INVALID_STATUS_TRANSITION");
        deliver(employee, id);
        call(post("/api/me/orders/" + id + "/return"), bearer(Role.CUSTOMER), null, 404);
        JsonNode returned = call(post("/api/me/orders/" + id + "/return"), me, null, 200);
        assertThat(returned.get("status").asString()).isEqualTo("RETURN_CREATED");
        assertThat(returned.get("returnTrackingNumber").asString()).matches("RET-[2-9A-Z]{10}");
        assertThat(stock(p)).isEqualTo(7); // back only after inspection
        call(post("/api/me/orders/" + id + "/return"), me, null, 409);
        assertError(adminPost(employee, id, "return-received", "{}", 409), "INVALID_STATUS_TRANSITION"); // not sent yet
        setStatus(employee, id, "RETURN_IN_TRANSIT", 200);
        assertThat(adminPost(employee, id, "return-received", "{}", 200).get("status").asString())
                .isEqualTo("RETURN_RECEIVED");
        assertThat(stock(p)).isEqualTo(10);
        adminPost(employee, id, "return-received", "{}", 409);
        assertThat(stock(p)).isEqualTo(10);
        JsonNode refunded = adminPost(employee, id, "refund", "{\"reference\":\"R1\"}", 200);
        assertThat(refunded.get("status").asString()).isEqualTo("REFUNDED");
        assertThat(refunded.get("group").asString()).isEqualTo("FINISHED");
        adminPost(employee, id, "refund", "{\"reference\":\"R2\"}", 409);

        long old = place(me, courierBody(u.getEmail(), p.getId(), 1)).get("id").asLong();
        deliver(employee, old);
        jdbc.update("update order_status_history set changed_at = now() - interval '15 days' "
                + "where order_id = ? and status = 'DELIVERED'", old);
        assertError(call(post("/api/me/orders/" + old + "/return"), me, null, 409), "RETURN_PERIOD_OVER");

        String email = unique("guestback").toLowerCase() + "@test.local";
        JsonNode guest = place(null, courierBody(email, p.getId(), 1));
        deliver(employee, guest.get("id").asLong());
        String body = "{\"number\":\"%s\",\"email\":\"%s\"}".formatted(guest.get("orderNumber").asString(), email);
        assertThat(call(post("/api/orders/track/return"), null, body, 200).get("returnTrackingNumber").asString())
                .startsWith("RET-");
    }

    @Test
    void oneIpCanRegisterOrOrderAsGuestWithThreeAddressesADay() throws Exception {
        Product p = createProduct(unique("Three"), "10.00", 50);
        String ip = "198.51.100.77";
        String first = unique("one").toLowerCase() + "@test.local";
        String body = "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"%s\",\"phone\":\"1\",\"password\":\"long-enough\"}";
        call(post("/api/auth/register").header("X-Real-IP", ip), null, body.formatted(first), 201);
        for (int i = 0; i < 2; i++) {
            call(post("/api/orders").header("X-Real-IP", ip), null,
                    courierBody(unique("more") + "@test.local", p.getId(), 1), 201);
        }
        String fourth = unique("four").toLowerCase() + "@test.local";
        assertError(call(post("/api/auth/register").header("X-Real-IP", ip), null, body.formatted(fourth), 429),
                "TOO_MANY_EMAILS");
        assertThat(userRepository.findByEmailIgnoreCase(fourth)).isEmpty();
        // an address used before is not counted again, and another IP has its own count
        assertError(call(post("/api/auth/register").header("X-Real-IP", ip), null, body.formatted(first), 409),
                "EMAIL_TAKEN");
        call(post("/api/auth/register").header("X-Real-IP", "198.51.100.78"), null, body.formatted(fourth), 201);
        jdbc.update("update ip_emails set used_at = now() - interval '25 hours' where ip = ?", ip);
        jdbc.update("update orders set client_ip = null where client_ip = ?", ip); // not the unpaid-order limit
        call(post("/api/orders").header("X-Real-IP", ip), null,
                courierBody(unique("later") + "@test.local", p.getId(), 1), 201);
    }

    @Test
    void aGuestCancelsWithOrderNumberAndEmail() throws Exception {
        Product p = createProduct(unique("GuestCancel"), "10.00", 10);
        String email = unique("guest").toLowerCase() + "@test.local";
        String number = place(null, courierBody(email, p.getId(), 2)).get("orderNumber").asString();
        String body = "{\"number\":\"%s\",\"email\":\"%s\"}";
        call(post("/api/orders/track/cancel"), null, body.formatted(number, "other@test.local"), 404);
        assertThat(call(post("/api/orders/track/cancel"), null, body.formatted(number, email), 200)
                .get("status").asString()).isEqualTo("CANCELLED");
        call(post("/api/orders/track/cancel"), null, body.formatted(number, email), 409);
        assertThat(stock(p)).isEqualTo(10);

        User u = createUser(Role.CUSTOMER);
        String own = place(bearer(u), courierBody(u.getEmail(), p.getId(), 1)).get("orderNumber").asString();
        assertError(call(post("/api/orders/track/cancel"), null, body.formatted(own, u.getEmail()), 409), "LOGIN_REQUIRED");
    }
}
