package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.product.Product;
import com.store.product.ProductStatus;
import com.store.user.Role;
import com.store.user.ShipmentMethod;
import com.store.user.User;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class OrderPlacementTest extends AbstractOrderTest {

    @Test
    void guestOrderDecrementsStockAndStartsAwaitingPayment() throws Exception {
        Product p = createProduct(unique("Lamp"), "25.50", 10);
        JsonNode o = placeGuest(p, 3);

        assertThat(o.get("status").asString()).isEqualTo("AWAITING_PAYMENT");
        assertThat(o.get("group").asString()).isEqualTo("ACTIVE");
        assertThat(o.get("orderNumber").asString()).matches("ST-\\d{4}-[2-9A-HJKMNP-Z]{10}");
        assertThat(o.get("userId").isNull()).isTrue();
        assertThat(o.get("totalAmount").decimalValue()).isEqualByComparingTo("76.50");
        assertThat(o.get("items").get(0).get("lineTotal").decimalValue()).isEqualByComparingTo("76.50");
        assertThat(o.get("history")).hasSize(1);
        assertThat(o.get("shippingAddress").get("city").asString()).isEqualTo("Kraków");
        assertThat(stock(p)).isEqualTo(7);
        assertThat(productRepository.findById(p.getId()).orElseThrow().getSoldCount()).isEqualTo(3);
    }

    @Test
    void clientSentPricesAreIgnoredAndDiscountPriceIsUsed() throws Exception {
        Product p = createProduct(unique("Chair"), "100.00", 10);
        // PERCENT 20 discount, active now
        Instant now = clock.instant();
        mvc.perform(post("/api/admin/discounts").header("Authorization", bearer(Role.MANAGER))
                .contentType("application/json")
                .content("{\"productId\":%d,\"type\":\"PERCENT\",\"value\":20,\"startsAt\":\"%s\",\"endsAt\":\"%s\"}"
                        .formatted(p.getId(), now.minus(Duration.ofHours(1)), now.plus(Duration.ofDays(1)))));

        String body = """
                {"items":[{"productId":%d,"quantity":2,"price":0.01,"unitPrice":0.01}],"totalAmount":0.01,
                 "contact":%s,"paymentMethod":"BANK_TRANSFER","shipmentMethod":"STORE_PICKUP"}""".formatted(p.getId(), contact(unique("a") + "@test.local"));
        JsonNode o = place(null, body);
        assertThat(o.get("items").get(0).get("unitPrice").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(o.get("totalAmount").decimalValue()).isEqualByComparingTo("160.00");
        assertThat(o.get("shippingAddress").isNull()).isTrue();

        // without a discount the regular price is used
        Product q = createProduct(unique("Desk"), "30.00", 10);
        String body2 = """
                {"items":[{"productId":%d,"quantity":1,"price":1}],"contact":%s,"paymentMethod":"BANK_TRANSFER","shipmentMethod":"STORE_PICKUP"}"""
                .formatted(q.getId(), contact(unique("a") + "@test.local"));
        assertThat(place(null, body2).get("totalAmount").decimalValue()).isEqualByComparingTo("30.00");
    }

    @Test
    void duplicateProductLinesAreMerged() throws Exception {
        Product p = createProduct(unique("Mug"), "5.00", 10);
        JsonNode o = place(null, courierBody(unique("m") + "@test.local", p.getId(), 2, p.getId(), 3));
        assertThat(o.get("items")).hasSize(1);
        assertThat(o.get("items").get(0).get("quantity").asInt()).isEqualTo(5);
        assertThat(stock(p)).isEqualTo(5);
    }

    @Test
    void insufficientStockIsConflictAndRollsBackTheWholeOrder() throws Exception {
        Product plenty = createProduct(unique("Plenty"), "5.00", 10);
        Product scarce = createProduct(unique("Scarce"), "5.00", 1);
        JsonNode err = call(post("/api/orders"), null,
                courierBody(unique("m") + "@test.local", plenty.getId(), 2, scarce.getId(), 2), 409);
        assertError(err, "INSUFFICIENT_STOCK");
        assertThat(err.get("message").asString()).contains(scarce.getName());
        assertThat(stock(plenty)).isEqualTo(10);
        assertThat(stock(scarce)).isEqualTo(1);
    }

    @Test
    void validationErrors() throws Exception {
        Product p = createProduct(unique("V"), "5.00", 10);
        String email = unique("v") + "@test.local";
        // empty items, zero quantity
        call(post("/api/orders"), null, "{\"items\":[],\"contact\":%s,\"paymentMethod\":\"BANK_TRANSFER\",\"shipmentMethod\":\"STORE_PICKUP\"}"
                .formatted(contact(email)), 400);
        call(post("/api/orders"), null, courierBody(email, p.getId(), 0), 400);
        // courier needs an address, locker needs a code
        call(post("/api/orders"), null, ("{\"items\":[{\"productId\":%d,\"quantity\":1}],\"contact\":%s,"
                + "\"paymentMethod\":\"BANK_TRANSFER\",\"shipmentMethod\":\"COURIER\"}").formatted(p.getId(), contact(email)), 400);
        call(post("/api/orders"), null, ("{\"items\":[{\"productId\":%d,\"quantity\":1}],\"contact\":%s,"
                + "\"paymentMethod\":\"BANK_TRANSFER\",\"shipmentMethod\":\"PARCEL_LOCKER\"}").formatted(p.getId(), contact(email)), 400);
        // unknown product
        assertError(call(post("/api/orders"), null, courierBody(email, 999999999L, 1), 404), "NOT_FOUND");
        assertThat(stock(p)).isEqualTo(10);
    }

    @Test
    void inactiveProductCannotBeOrdered() throws Exception {
        Product p = createProduct(unique("Gone"), "5.00", 10);
        p.setStatus(ProductStatus.INACTIVE);
        productRepository.saveAndFlush(p);
        assertError(call(post("/api/orders"), null, courierBody(unique("g") + "@test.local", p.getId(), 1), 409),
                "INSUFFICIENT_STOCK");
    }

    @Test
    void phasingOutProductBecomesInactiveWhenSoldOut() throws Exception {
        Product p = createProduct(unique("Phase"), "5.00", 3);
        p.setStatus(ProductStatus.PHASING_OUT);
        productRepository.saveAndFlush(p);

        placeGuest(p, 2);
        assertThat(productRepository.findById(p.getId()).orElseThrow().getStatus()).isEqualTo(ProductStatus.PHASING_OUT);
        placeGuest(p, 1);
        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertThat(after.getStock()).isZero();
        assertThat(after.getStatus()).isEqualTo(ProductStatus.INACTIVE);
        call(post("/api/orders"), null, courierBody(unique("g") + "@test.local", p.getId(), 1), 409);
    }

    @Test
    void parcelLockerOrderUpdatesTheCustomersShipmentPreference() throws Exception {
        User customer = createUser(Role.CUSTOMER);
        Product p = createProduct(unique("Locker"), "5.00", 10);
        String body = ("{\"items\":[{\"productId\":%d,\"quantity\":1}],\"contact\":%s,"
                + "\"paymentMethod\":\"BANK_TRANSFER\",\"shipmentMethod\":\"PARCEL_LOCKER\",\"parcelLockerCode\":\"KRA01M\"}")
                .formatted(p.getId(), contact(customer.getEmail()));
        JsonNode o = place(bearer(customer), body);
        assertThat(o.get("userId").asLong()).isEqualTo(customer.getId());
        assertThat(o.get("parcelLockerCode").asString()).isEqualTo("KRA01M");

        User stored = userRepository.findById(customer.getId()).orElseThrow();
        assertThat(stored.getPreferredShipmentMethod()).isEqualTo(ShipmentMethod.PARCEL_LOCKER);
        assertThat(stored.getLastParcelLockerCode()).isEqualTo("KRA01M");

        // a later courier order changes the method but keeps the last locker
        place(bearer(customer), courierBody(customer.getEmail(), p.getId(), 1));
        stored = userRepository.findById(customer.getId()).orElseThrow();
        assertThat(stored.getPreferredShipmentMethod()).isEqualTo(ShipmentMethod.COURIER);
        assertThat(stored.getLastParcelLockerCode()).isEqualTo("KRA01M");

        // a guest order touches no user
        placeGuest(p, 1);
    }

    @Test
    void trackingNeedsNumberAndMatchingEmail() throws Exception {
        Product p = createProduct(unique("Track"), "5.00", 10);
        String email = unique("Track") + "@Test.local";
        JsonNode o = place(null, courierBody(email, p.getId(), 1));
        String number = o.get("orderNumber").asString();

        JsonNode found = track(number.toLowerCase(), email.toUpperCase(), 200);
        assertThat(found.get("orderNumber").asString()).isEqualTo(number);
        assertThat(found.get("items")).hasSize(1);
        // no personal data, whatever the field is called
        for (String hidden : List.of("id", "userId", "contact", "shippingAddress", "parcelLockerCode", "refundReference")) {
            assertThat(found.has(hidden)).as(hidden).isFalse();
        }
        assertThat(found.toString()).doesNotContain("Gina", "Guest", "Floriańska", email.toLowerCase());
        assertError(track(number, "other@test.local", 404), "NOT_FOUND");
        track("ST-1999-000000", email, 404);
        // the old GET with personal data in the URL is gone
        assertThat(mvc.perform(get("/api/orders/track").param("number", number).param("email", email))
                .andReturn().getResponse().getStatus()).isNotEqualTo(200);
    }

    private JsonNode track(String number, String email, int expected) throws Exception {
        return call(post("/api/orders/track"), null,
                "{\"number\":\"%s\",\"email\":\"%s\"}".formatted(number, email), expected);
    }

    @Test
    void myOrdersAndConfirmDeliveryAreOwnerOnly() throws Exception {
        User owner = createUser(Role.CUSTOMER);
        User other = createUser(Role.CUSTOMER);
        String employee = bearer(Role.EMPLOYEE);
        Product p = createProduct(unique("Mine"), "5.00", 10);
        JsonNode mine = place(bearer(owner), courierBody(owner.getEmail(), p.getId(), 1));
        placeGuest(p, 1);
        long id = mine.get("id").asLong();

        JsonNode list = call(get("/api/me/orders"), bearer(owner), null, 200);
        assertThat(list).hasSize(1);
        assertThat(call(get("/api/me/orders"), bearer(other), null, 200)).isEmpty();

        // not shipped yet
        assertError(call(post("/api/me/orders/" + id + "/confirm-delivery"), bearer(owner), null, 409),
                "INVALID_STATUS_TRANSITION");
        ship(employee, id);
        // someone else's order looks like it does not exist
        call(post("/api/me/orders/" + id + "/confirm-delivery"), bearer(other), null, 404);
        JsonNode done = call(post("/api/me/orders/" + id + "/confirm-delivery"), bearer(owner), null, 200);
        assertThat(done.get("status").asString()).isEqualTo("DELIVERED");
        assertThat(done.get("group").asString()).isEqualTo("FINISHED");
        // and again: DELIVERED -> DELIVERED is not a transition
        call(post("/api/me/orders/" + id + "/confirm-delivery"), bearer(owner), null, 409);
    }

    @Test
    void customerViewsHideNotesButKeepTheCancellationReason() throws Exception {
        Product p = createProduct(unique("Notes"), "5.00", 10);
        User owner = createUser(Role.CUSTOMER);
        String auth = bearer(owner);
        String employee = bearer(Role.EMPLOYEE);
        long shippedId = place(auth, courierBody(owner.getEmail(), p.getId(), 1)).get("id").asLong();
        ship(employee, shippedId);
        long cancelledId = place(auth, courierBody(owner.getEmail(), p.getId(), 1)).get("id").asLong();
        adminPost(employee, cancelledId, "cancel", "{\"reason\":\"out of budget\"}", 200);

        JsonNode confirmed = call(post("/api/me/orders/" + shippedId + "/confirm-delivery"), auth, null, 200);
        assertThat(confirmed.get("history")).allMatch(h -> h.get("note").isNull() && h.get("changedBy").isNull());
        JsonNode mine = call(get("/api/me/orders"), auth, null, 200);
        for (JsonNode order : mine) {
            assertThat(order.get("history")).allMatch(h -> h.get("note").isNull() && h.get("changedBy").isNull());
        }
        assertThat(mine.get(0).get("cancellationReason").asString()).isEqualTo("out of budget");
    }

    @Test
    void historyShowsStaffNamesOnlyToStaff() throws Exception {
        Product p = createProduct(unique("Hist"), "5.00", 10);
        String email = unique("h") + "@test.local";
        JsonNode o = place(null, courierBody(email, p.getId(), 1));
        long id = o.get("id").asLong();
        User staff = createUser(Role.EMPLOYEE);
        adminPost(bearer(staff), id, "mark-paid", "{\"note\":\"cash\"}", 200);

        JsonNode adminView = adminGet(bearer(staff), id);
        JsonNode last = adminView.get("history").get(1);
        assertThat(last.get("status").asString()).isEqualTo("IN_REALIZATION");
        assertThat(last.get("changedBy").asString()).isEqualTo(staff.fullName());
        assertThat(last.get("note").asString()).isEqualTo("cash");
        assertThat(adminView.get("paidAt").isNull()).isFalse();

        JsonNode publicView = track(o.get("orderNumber").asString(), email, 200);
        assertThat(publicView.get("history").get(1).get("changedBy").isNull()).isTrue();
        assertThat(publicView.get("history").get(1).get("note").isNull()).isTrue();
    }
}
