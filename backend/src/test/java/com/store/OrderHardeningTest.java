package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.order.Order;
import com.store.order.OrderRepository;
import com.store.order.OrderService;
import com.store.order.OrderStatus;
import com.store.order.UnpaidOrderExpiryJob;
import com.store.product.Product;
import com.store.product.ProductStatus;
import com.store.user.User;
import com.store.user.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Payment deadline, automatic cancellation, order limits and the return of phased-out products. */
class OrderHardeningTest extends AbstractOrderTest {

    @Autowired OrderRepository orders;
    @Autowired OrderService service;

    private JsonNode placeNew(Product p, int qty) throws Exception {
        return place(null, courierBody(unique("pay") + "@test.local", p.getId(), qty));
    }

    private void placeFrom(String ip, Product p, int qty, int expected) throws Exception {
        call(post("/api/orders").header("X-Real-IP", ip), null,
                courierBody(unique("ip") + "@test.local", p.getId(), qty), expected);
    }

    private void setDue(long id, Instant due) {
        Order o = orders.findById(id).orElseThrow();
        o.setPaymentDueAt(due);
        orders.saveAndFlush(o);
    }

    private OrderStatus status(long id) {
        return orders.findById(id).orElseThrow().getStatus();
    }

    private Product phasingOut(int stock) {
        Product p = createProduct(unique("Phase"), "10.00", stock);
        p.setStatus(ProductStatus.PHASING_OUT);
        return productRepository.saveAndFlush(p);
    }

    private ProductStatus productStatus(Product p) {
        return productRepository.findById(p.getId()).orElseThrow().getStatus();
    }

    @Test
    void everyOrderUsesFastPaymentWith24Hours() throws Exception {
        Product p = createProduct(unique("Due"), "10.00", 10);
        // a method sent by the client, such as the removed bank transfer, is ignored
        String body = courierBody(unique("due") + "@test.local", p.getId(), 1)
                .replaceFirst("\\{", "{\"paymentMethod\":\"BANK_TRANSFER\",");
        JsonNode o = place(null, body);
        assertThat(o.get("paymentMethod").asString()).isEqualTo("FAST");
        assertThat(Duration.between(Instant.parse(o.get("createdAt").asString()),
                Instant.parse(o.get("paymentDueAt").asString()))).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void jobCancelsOnlyOverdueUnpaidOrdersAndReturnsStockOnce() throws Exception {
        Product p = createProduct(unique("Expire"), "10.00", 10);
        long overdue = placeNew(p, 3).get("id").asLong();
        long notDue = placeNew(p, 2).get("id").asLong();
        long paid = placeNew(p, 1).get("id").asLong();
        String employee = bearer(Role.EMPLOYEE);
        adminPost(employee, paid, "mark-paid", null, 200);
        setDue(overdue, clock.instant().minusSeconds(1));
        setDue(paid, clock.instant().minusSeconds(1));

        UnpaidOrderExpiryJob job = new UnpaidOrderExpiryJob(orders, service, clock);
        job.expireOverdue();
        job.expireOverdue();

        assertThat(status(overdue)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(status(notDue)).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(status(paid)).isEqualTo(OrderStatus.IN_REALIZATION);
        assertThat(stock(p)).isEqualTo(7);
        assertThat(deliveries.findByProductIdOrderByIdAsc(p.getId())).hasSize(1);
        JsonNode o = adminGet(employee, overdue);
        assertThat(o.get("cancellationReason").asString()).isEqualTo("No payment received in time");
        JsonNode last = o.get("history").get(o.get("history").size() - 1);
        assertThat(last.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(last.get("changedBy").isNull()).isTrue();
    }

    @Test
    void expiryAndMarkPaidAtTheSameTimeHaveOneWinner() throws Exception {
        String employee = bearer(Role.EMPLOYEE);
        for (int round = 0; round < 5; round++) {
            Product p = createProduct(unique("Race"), "10.00", 5);
            long id = placeNew(p, 2).get("id").asLong();
            setDue(id, clock.instant().minusSeconds(1));
            CyclicBarrier start = new CyclicBarrier(2);
            boolean expired;
            int paidStatus;
            try (var pool = Executors.newFixedThreadPool(2)) {
                Future<Boolean> expiry = pool.submit(() -> {
                    start.await();
                    return service.expireIfUnpaid(id);
                });
                Future<Integer> pay = pool.submit((Callable<Integer>) () -> {
                    start.await();
                    return mvc.perform(post("/api/admin/orders/" + id + "/mark-paid").header("Authorization", employee))
                            .andReturn().getResponse().getStatus();
                });
                expired = expiry.get();
                paidStatus = pay.get();
            }
            assertThat(paidStatus).isEqualTo(expired ? 409 : 200);
            assertThat(status(id)).isEqualTo(expired ? OrderStatus.CANCELLED : OrderStatus.IN_REALIZATION);
            assertThat(stock(p)).isEqualTo(expired ? 5 : 3);
        }
    }

    @Test
    void regularEmployeeCanCancelAnOrder() throws Exception {
        Product p = createProduct(unique("EmpCancel"), "10.00", 5);
        long id = placeGuest(p, 2).get("id").asLong();
        JsonNode o = adminPost(bearer(Role.EMPLOYEE), id, "cancel", "{\"reason\":\"asked by phone\"}", 200);
        assertThat(o.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(stock(p)).isEqualTo(5);
    }

    @Test
    void quantityLimitsApplyAfterMergingLines() throws Exception {
        Product p = createProduct(unique("Limit"), "10.00", 100);
        String email = unique("limit") + "@test.local";
        assertError(call(post("/api/orders"), null, courierBody(email, p.getId(), 11), 400), "BAD_REQUEST");
        assertError(call(post("/api/orders"), null, courierBody(email, p.getId(), 6, p.getId(), 5), 400), "BAD_REQUEST");
        place(null, courierBody(email, p.getId(), 10));

        long[] sixProducts = new long[12];
        for (int i = 0; i < 6; i++) {
            sixProducts[2 * i] = createProduct(unique("Many"), "1.00", 100).getId();
            sixProducts[2 * i + 1] = 9;
        }
        assertError(call(post("/api/orders"), null, courierBody(email, sixProducts), 400), "BAD_REQUEST");
        assertThat(stock(p)).isEqualTo(90);
    }

    @Test
    void thirdUnpaidOrderOfOneEmailIsRejected() throws Exception {
        Product p = createProduct(unique("Unpaid"), "10.00", 100);
        String email = unique("unpaid") + "@test.local";
        long first = place(null, courierBody(email, p.getId(), 1)).get("id").asLong();
        place(null, courierBody(email, p.getId(), 1));
        assertError(call(post("/api/orders"), null, courierBody(email.toUpperCase(), p.getId(), 1), 409),
                "TOO_MANY_UNPAID_ORDERS");
        adminPost(bearer(Role.EMPLOYEE), first, "mark-paid", null, 200);
        place(null, courierBody(email, p.getId(), 1));
    }

    @Test
    void unpaidOrdersAndPiecesAreLimitedPerAddress() throws Exception {
        Product p = createProduct(unique("Ip"), "10.00", 100);
        placeFrom("192.0.2.1", p, 1, 201);
        placeFrom("192.0.2.1", p, 1, 201);
        placeFrom("192.0.2.1", p, 1, 409);
        placeFrom("192.0.2.2", p, 1, 201);

        // one IPv6 /64 is one visitor
        placeFrom("2001:db8:5:5::1", p, 1, 201);
        placeFrom("2001:db8:5:5::2", p, 1, 201);
        placeFrom("2001:db8:5:5::3", p, 1, 409);
    }

    @Test
    void onePersonCanHaveTwoOrdersOnTheAccountAndTwoAsGuest() throws Exception {
        Product p = createProduct(unique("Four"), "10.00", 100);
        User user = createUser(Role.CUSTOMER);
        String account = bearer(user);
        String guestEmail = unique("four") + "@test.local";
        String ip = "192.0.2.77";
        for (int i = 0; i < 2; i++) {
            call(post("/api/orders").header("X-Real-IP", ip), null, courierBody(guestEmail, p.getId(), 1), 201);
        }
        for (int i = 0; i < 2; i++) {
            call(post("/api/orders").header("X-Real-IP", ip), account, courierBody(user.getEmail(), p.getId(), 1), 201);
        }
        assertError(call(post("/api/orders").header("X-Real-IP", ip), null,
                courierBody(unique("other") + "@test.local", p.getId(), 1), 409), "TOO_MANY_UNPAID_ORDERS");
        // the account limit holds from another address and with another contact email too
        assertError(call(post("/api/orders").header("X-Real-IP", "192.0.2.78"), account,
                courierBody(unique("alias") + "@test.local", p.getId(), 1), 409), "TOO_MANY_UNPAID_ORDERS");
        assertThat(stock(p)).isEqualTo(96);
    }

    @Test
    void anAccountCanReserveTwentyPieces() throws Exception {
        Product a = createProduct(unique("UserA"), "10.00", 100);
        Product b = createProduct(unique("UserB"), "10.00", 100);
        User user = createUser(Role.CUSTOMER);
        String account = bearer(user);
        place(account, courierBody(user.getEmail(), a.getId(), 10, b.getId(), 5));
        assertError(call(post("/api/orders"), account, courierBody(user.getEmail(), a.getId(), 6), 409),
                "TOO_MANY_RESERVED_PIECES");
        place(account, courierBody(user.getEmail(), a.getId(), 5)); // exactly 20
        assertThat(stock(a)).isEqualTo(85);
        // guest orders are not part of the account's limit
        place(null, courierBody(unique("guest") + "@test.local", a.getId(), 10));
    }

    @Test
    void adminChangesTheLimitsAndPaymentFreesTheReservation() throws Exception {
        String admin = bearer(Role.ADMIN);
        String url = "/api/admin/settings/order-limits";
        JsonNode defaults = call(get(url), admin, null, 200);
        assertThat(defaults.toString()).contains("\"maxUnpaidPerEmail\":2", "\"maxUnpaidPerUser\":2", "\"maxUnpaidPerIp\":2",
                "\"maxReservedPiecesPerIp\":50", "\"maxReservedPiecesPerUser\":20", "\"maxEmailsPerIp\":3");
        try {
            call(put(url), admin, "{\"maxUnpaidPerEmail\":0,\"maxUnpaidPerUser\":1,\"maxUnpaidPerIp\":1,\"maxReservedPiecesPerIp\":1,\"maxReservedPiecesPerUser\":1,\"maxEmailsPerIp\":9}", 400);
            call(put(url), admin, "{\"maxUnpaidPerEmail\":9,\"maxUnpaidPerUser\":9,\"maxUnpaidPerIp\":9,\"maxReservedPiecesPerIp\":5,\"maxReservedPiecesPerUser\":20,\"maxEmailsPerIp\":9}", 200);
            Product p = createProduct(unique("Pieces"), "10.00", 100);
            String email = unique("pieces") + "@test.local";
            long id = call(post("/api/orders").header("X-Real-IP", "192.0.2.50"), null,
                    courierBody(email, p.getId(), 4), 201).get("id").asLong();
            assertError(call(post("/api/orders").header("X-Real-IP", "192.0.2.50"), null,
                    courierBody(email, p.getId(), 2), 409), "TOO_MANY_RESERVED_PIECES");
            assertThat(stock(p)).isEqualTo(96);
            adminPost(bearer(Role.EMPLOYEE), id, "mark-paid", null, 200);
            assertThat(orders.findById(id).orElseThrow().getClientIp()).isNull();
            placeFrom("192.0.2.50", p, 5, 201);
        } finally {
            call(put(url), admin, defaults.toString(), 200);
        }
    }

    @Test
    void emailOfAnAccountCanOnlyBeUsedByThatAccount() throws Exception {
        Product p = createProduct(unique("Owned"), "10.00", 10);
        User owner = createUser(Role.CUSTOMER);
        String body = courierBody(owner.getEmail().toUpperCase(), p.getId(), 1);
        assertError(call(post("/api/orders"), null, body, 409), "EMAIL_TAKEN");
        assertThat(stock(p)).isEqualTo(10);
        // a signed-in buyer's order always gets the account's own email
        User other = createUser(Role.CUSTOMER);
        assertThat(call(post("/api/orders"), bearer(other), body, 201).get("contact").get("email").asString())
                .isEqualToIgnoringCase(other.getEmail());
        place(bearer(owner), body);

        long guest = placeGuest(p, 1).get("id").asLong();
        String correction = "{\"contact\":%s,\"address\":%s}".formatted(contact(owner.getEmail()), ADDRESS);
        assertError(adminPatch(bearer(Role.EMPLOYEE), guest, "contact", correction, 409), "EMAIL_TAKEN");
    }

    @Test
    void soldOutPhasingOutProductComesBackWhenStockReturns() throws Exception {
        Product p = phasingOut(2);
        long id = placeGuest(p, 2).get("id").asLong();
        assertThat(productStatus(p)).isEqualTo(ProductStatus.INACTIVE);
        adminPost(bearer(Role.EMPLOYEE), id, "cancel", "{\"reason\":\"x\"}", 200);
        assertThat(productStatus(p)).isEqualTo(ProductStatus.PHASING_OUT);
        assertThat(stock(p)).isEqualTo(2);
        // and it is deactivated again when it sells out again
        placeGuest(p, 2);
        assertThat(productStatus(p)).isEqualTo(ProductStatus.INACTIVE);
    }

    @Test
    void productDeactivatedByAManagerStaysInactive() throws Exception {
        Product p = phasingOut(2);
        long id = placeGuest(p, 2).get("id").asLong();
        call(patch("/api/admin/products/" + p.getId() + "/status"), bearer(Role.MANAGER),
                "{\"status\":\"INACTIVE\"}", 200);
        adminPost(bearer(Role.EMPLOYEE), id, "cancel", "{\"reason\":\"x\"}", 200);
        assertThat(productStatus(p)).isEqualTo(ProductStatus.INACTIVE);
    }

    @Test
    void tooLongOrUnsafeInputIsA400() throws Exception {
        Product p = createProduct(unique("Long"), "10.00", 5);
        String body = courierBody(unique("l") + "@test.local", p.getId(), 1);
        for (String bad : List.of(body.replace("31-021", "9".repeat(21)), body.replace("Gina", "G".repeat(101)))) {
            assertError(call(post("/api/orders"), null, bad, 400), "VALIDATION_FAILED");
        }
        String manager = bearer(Role.MANAGER);
        String product = "{\"name\":\"n\",\"categories\":[\"c\"],\"regularPrice\":%s,\"costPrice\":1,\"stock\":1,\"imageUrl\":\"%s\"}";
        for (String url : List.of("javascript:alert(1)", "http://example.com/a.png", "https://")) {
            assertError(call(post("/api/admin/products"), manager, product.formatted("10", url), 400), "VALIDATION_FAILED");
        }
        assertError(call(post("/api/admin/products"), manager, product.formatted("99999999999", ""), 400), "VALIDATION_FAILED");
        assertError(call(post("/api/admin/products"), manager, product.formatted("1.234", ""), 400), "VALIDATION_FAILED");
        call(post("/api/admin/products"), manager, product.formatted("10", "https://example.com/a.png"), 201);
        long id = placeGuest(p, 1).get("id").asLong();
        assertError(adminPost(bearer(Role.EMPLOYEE), id, "cancel", "{\"reason\":\"" + "r".repeat(901) + "\"}", 400),
                "VALIDATION_FAILED");
        adminPost(bearer(Role.EMPLOYEE), id, "cancel", "{\"reason\":\"" + "r".repeat(900) + "\"}", 200);
    }
}
