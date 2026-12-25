package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.store.product.Product;
import com.store.product.StockDelivery;
import com.store.product.StockSource;
import com.store.user.Role;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class OrderLifecycleTest extends AbstractOrderTest {

    private String employee;

    @org.junit.jupiter.api.BeforeEach
    void employee() {
        employee = bearer(Role.EMPLOYEE);
    }

    // ---------- status machine ----------

    @Test
    void happyPathFollowsTheStatusMachine() throws Exception {
        Product p = createProduct(unique("Flow"), "10.00", 5);
        long id = placeGuest(p, 1).get("id").asLong();

        JsonNode paid = adminPost(employee, id, "mark-paid", null, 200);
        assertThat(paid.get("status").asString()).isEqualTo("IN_REALIZATION");
        assertThat(paid.get("paidAt").isNull()).isFalse();
        assertThat(setStatus(employee, id, "AWAITING_COURIER", 200).get("status").asString()).isEqualTo("AWAITING_COURIER");
        adminPatch(employee, id, "shipment", "{\"carrier\":\"InPost\",\"trackingNumber\":\"ABC123\"}", 200);
        JsonNode shipped = setStatus(employee, id, "SHIPPED", 200);
        assertThat(shipped.get("trackingNumber").asString()).isEqualTo("ABC123");
        assertThat(shipped.get("carrier").asString()).isEqualTo("InPost");
        JsonNode delivered = setStatus(employee, id, "DELIVERED", 200);
        assertThat(delivered.get("group").asString()).isEqualTo("FINISHED");
        assertThat(delivered.get("history").findValuesAsString("status").stream().distinct().toList())
                .containsExactly("AWAITING_PAYMENT", "IN_REALIZATION", "AWAITING_COURIER", "SHIPPED", "DELIVERED");
        // corrections (shipment edit) add a history row that repeats the current status with a note
    }

    @Test
    void invalidTransitionsAreRejected() throws Exception {
        Product p = createProduct(unique("Bad"), "10.00", 5);
        long id = placeGuest(p, 1).get("id").asLong();

        // from AWAITING_PAYMENT only mark-paid works
        for (String target : List.of("IN_REALIZATION", "AWAITING_COURIER", "SHIPPED", "DELIVERED", "CANCELLED")) {
            assertError(setStatus(employee, id, target, 409), "INVALID_STATUS_TRANSITION");
        }
        adminPost(employee, id, "mark-paid", null, 200);
        assertError(adminPost(employee, id, "mark-paid", null, 409), "INVALID_STATUS_TRANSITION");
        // IN_REALIZATION cannot skip ahead or go back
        for (String target : List.of("SHIPPED", "DELIVERED", "AWAITING_PAYMENT", "CANCELLED")) {
            assertError(setStatus(employee, id, target, 409), "INVALID_STATUS_TRANSITION");
        }
        setStatus(employee, id, "AWAITING_COURIER", 200);
        assertError(setStatus(employee, id, "IN_REALIZATION", 409), "INVALID_STATUS_TRANSITION");
        assertError(setStatus(employee, id, "DELIVERED", 409), "INVALID_STATUS_TRANSITION");
        // a missing status is a validation error
        adminPatch(employee, id, "status", "{}", 400);
        assertThat(adminGet(employee, id).get("status").asString()).isEqualTo("AWAITING_COURIER");
    }

    @Test
    void shippedNeedsATrackingNumber() throws Exception {
        Product p = createProduct(unique("NoTrack"), "10.00", 5);
        long id = placeGuest(p, 1).get("id").asLong();
        adminPost(employee, id, "mark-paid", null, 200);
        setStatus(employee, id, "AWAITING_COURIER", 200);

        assertError(setStatus(employee, id, "SHIPPED", 409), "INVALID_STATUS_TRANSITION");
        adminPatch(employee, id, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\" \"}", 400);
        assertThat(adminGet(employee, id).get("status").asString()).isEqualTo("AWAITING_COURIER");

        adminPatch(employee, id, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\"T-1\"}", 200);
        assertThat(setStatus(employee, id, "SHIPPED", 200).get("status").asString()).isEqualTo("SHIPPED");
    }

    @Test
    void shipmentAndContactEditsAreLimitedByStatus() throws Exception {
        Product p = createProduct(unique("Edit"), "10.00", 5);
        long id = placeGuest(p, 1).get("id").asLong();
        String fixed = "{\"contact\":{\"firstName\":\"Gina\",\"lastName\":\"Fixed\",\"email\":\"Fixed@Test.local\","
                + "\"phone\":\"999\"},\"address\":{\"street\":\"Nowa 5\",\"city\":\"Łódź\",\"postalCode\":\"90-001\","
                + "\"country\":\"Poland\"}}";
        JsonNode corrected = adminPatch(employee, id, "contact", fixed, 200);
        assertThat(corrected.get("contact").get("lastName").asString()).isEqualTo("Fixed");
        assertThat(corrected.get("contact").get("email").asString()).isEqualTo("fixed@test.local");
        assertThat(corrected.get("shippingAddress").get("city").asString()).isEqualTo("Łódź");

        ship(employee, id);
        assertError(adminPatch(employee, id, "contact", fixed, 409), "INVALID_STATUS_TRANSITION");
        // the tracking number can still be corrected while shipped, but not after delivery
        adminPatch(employee, id, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\"FIXED\"}", 200);
        setStatus(employee, id, "DELIVERED", 200);
        assertError(adminPatch(employee, id, "shipment", "{\"carrier\":\"DPD\",\"trackingNumber\":\"LATE\"}", 409),
                "INVALID_STATUS_TRANSITION");
    }

    @Test
    void adminListFiltersByGroupStatusAndSearch() throws Exception {
        Product p = createProduct(unique("List"), "10.00", 9);
        String marker = unique("zz");
        JsonNode a = place(null, courierBody(marker + "@test.local", p.getId(), 1));
        JsonNode b = place(null, courierBody(marker + "@test.local", p.getId(), 1));
        adminPost(employee, b.get("id").asLong(), "mark-paid", null, 200);
        adminPost(employee, b.get("id").asLong(), "cancel", "{\"reason\":\"x\"}", 200);

        JsonNode all = call(get("/api/admin/orders").param("q", marker), employee, null, 200);
        assertThat(all.get("totalElements").asInt()).isEqualTo(2);
        // newest first
        assertThat(all.get("content").get(0).get("id").asLong()).isEqualTo(b.get("id").asLong());
        assertThat(all.get("content").get(0).get("itemCount").asInt()).isEqualTo(1);
        assertThat(all.get("content").get(0).get("guest").asBoolean()).isTrue();

        JsonNode active = call(get("/api/admin/orders").param("q", marker).param("group", "ACTIVE"), employee, null, 200);
        assertThat(active.get("totalElements").asInt()).isEqualTo(1);
        assertThat(active.get("content").get(0).get("id").asLong()).isEqualTo(a.get("id").asLong());
        JsonNode cancelling = call(get("/api/admin/orders").param("q", marker).param("group", "CANCELLING"), employee, null, 200);
        assertThat(cancelling.get("totalElements").asInt()).isEqualTo(1);
        JsonNode byStatus = call(get("/api/admin/orders").param("q", marker).param("status", "AWAITING_PAYMENT"), employee, null, 200);
        assertThat(byStatus.get("totalElements").asInt()).isEqualTo(1);
        JsonNode byNumber = call(get("/api/admin/orders").param("q", a.get("orderNumber").asString().toLowerCase()), employee, null, 200);
        assertThat(byNumber.get("totalElements").asInt()).isEqualTo(1);
        JsonNode byName = call(get("/api/admin/orders").param("q", "gina guest").param("size", "5"), employee, null, 200);
        assertThat(byName.get("totalElements").asInt()).isGreaterThanOrEqualTo(2);
        call(get("/api/admin/orders").param("group", "NOPE"), employee, null, 400);
    }

    // ---------- cancellation paths (rule 5a) ----------

    @Test
    void unpaidOrderIsCancelledImmediatelyAndStockIsRestored() throws Exception {
        Product p = createProduct(unique("Unpaid"), "10.00", 5);
        long id = placeGuest(p, 2).get("id").asLong();
        assertThat(stock(p)).isEqualTo(3);

        adminPost(employee, id, "cancel", "{}", 400); // a reason is required
        assertThat(stock(p)).isEqualTo(3);
        JsonNode cancelled = adminPost(employee, id, "cancel", "{\"reason\":\"customer asked\"}", 200);
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("group").asString()).isEqualTo("FINISHED");
        assertThat(cancelled.get("cancellationReason").asString()).isEqualTo("customer asked");
        assertThat(cancelled.get("cancelledAt").isNull()).isFalse();
        assertThat(stock(p)).isEqualTo(5);
        assertThat(cancelled.get("items").get(0).get("restockedQuantity").asInt()).isEqualTo(2);

        // a repeated cancel is rejected and adds nothing
        assertError(adminPost(employee, id, "cancel", "{\"reason\":\"again\"}", 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(p)).isEqualTo(5);
        assertThat(deliveries.findByProductIdOrderByIdAsc(p.getId())).hasSize(1);
        // nothing to refund for an unpaid order
        assertError(adminPost(employee, id, "refund", "{\"reference\":\"R\"}", 409), "INVALID_STATUS_TRANSITION");
    }

    @Test
    void paidOrderWaitsForRefundWithStockBackThenIsCancelled() throws Exception {
        Product p = createProduct(unique("Paid"), "40.00", 5);
        long id = placeGuest(p, 2).get("id").asLong();
        adminPost(employee, id, "mark-paid", null, 200);
        setStatus(employee, id, "AWAITING_COURIER", 200);

        JsonNode c = adminPost(employee, id, "cancel", "{\"reason\":\"out of delivery area\"}", 200);
        assertThat(c.get("status").asString()).isEqualTo("CANCELLED_AWAITING_REFUND");
        assertThat(c.get("group").asString()).isEqualTo("CANCELLING");
        assertThat(stock(p)).isEqualTo(5);
        assertError(adminPost(employee, id, "cancel", "{\"reason\":\"again\"}", 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(p)).isEqualTo(5);

        // refund validation
        adminPost(employee, id, "refund", "{\"reference\":\"\"}", 400);
        adminPost(employee, id, "refund", "{\"amount\":0,\"reference\":\"R\"}", 400);
        adminPost(employee, id, "refund", "{\"amount\":80.01,\"reference\":\"R\"}", 400);
        JsonNode refunded = adminPost(employee, id, "refund", "{\"reference\":\"TRANSFER-1\"}", 200);
        assertThat(refunded.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(refunded.get("refundAmount").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(refunded.get("refundReference").asString()).isEqualTo("TRANSFER-1");
        assertThat(refunded.get("refundedAt").isNull()).isFalse();
        assertError(adminPost(employee, id, "refund", "{\"reference\":\"TWICE\"}", 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(p)).isEqualTo(5);
        assertThat(refunded.get("history").findValuesAsString("status"))
                .containsExactly("AWAITING_PAYMENT", "IN_REALIZATION", "AWAITING_COURIER",
                        "CANCELLED_AWAITING_REFUND", "CANCELLED");
    }

    @Test
    void partialRefundAmountIsAllowed() throws Exception {
        Product p = createProduct(unique("Partial"), "40.00", 5);
        long id = placeGuest(p, 1).get("id").asLong();
        adminPost(employee, id, "mark-paid", null, 200);
        adminPost(employee, id, "cancel", "{\"reason\":\"x\"}", 200);
        JsonNode r = adminPost(employee, id, "refund", "{\"amount\":35.5,\"reference\":\"P\"}", 200);
        assertThat(r.get("refundAmount").decimalValue()).isEqualByComparingTo("35.50");
    }

    @Test
    void shippedOrderReturnsThenOnlyRestockableQuantityIsAddedBack() throws Exception {
        Product a = createProduct(unique("RetA"), "10.00", 10);
        Product b = createProduct(unique("RetB"), "20.00", 10);
        JsonNode order = place(null, courierBody(unique("ret") + "@test.local", a.getId(), 3, b.getId(), 2));
        long id = order.get("id").asLong();
        long itemA = order.get("items").get(0).get("id").asLong();
        assertThat(stock(a)).isEqualTo(7);
        assertThat(stock(b)).isEqualTo(8);
        ship(employee, id);

        // 1. cancel after shipping: RETURN_IN_TRANSIT, stock NOT returned
        JsonNode c = adminPost(employee, id, "cancel", "{\"reason\":\"does not fit\"}", 200);
        assertThat(c.get("status").asString()).isEqualTo("RETURN_IN_TRANSIT");
        assertThat(c.get("group").asString()).isEqualTo("CANCELLING");
        assertThat(stock(a)).isEqualTo(7);
        assertThat(stock(b)).isEqualTo(8);
        assertError(adminPost(employee, id, "cancel", "{\"reason\":\"again\"}", 409), "INVALID_STATUS_TRANSITION");
        assertError(adminPost(employee, id, "refund", "{\"reference\":\"R\"}", 409), "INVALID_STATUS_TRANSITION");

        JsonNode withReturn = adminPatch(employee, id, "return-shipment", "{\"returnTrackingNumber\":\"RET-77\"}", 200);
        assertThat(withReturn.get("returnTrackingNumber").asString()).isEqualTo("RET-77");

        // invalid inspections change nothing
        adminPost(employee, id, "return-received", "{\"items\":[{\"orderItemId\":%d,\"restockQuantity\":4}]}".formatted(itemA), 400);
        adminPost(employee, id, "return-received", "{\"items\":[{\"orderItemId\":%d,\"restockQuantity\":-1}]}".formatted(itemA), 400);
        adminPost(employee, id, "return-received", "{\"items\":[{\"orderItemId\":999999999,\"restockQuantity\":1}]}", 400);
        assertThat(stock(a)).isEqualTo(7);

        // 2. received and inspected: one of three of A is damaged, B (not listed) comes back in full
        JsonNode r = adminPost(employee, id, "return-received",
                "{\"items\":[{\"orderItemId\":%d,\"restockQuantity\":2}],\"note\":\"one cracked\"}".formatted(itemA), 200);
        assertThat(r.get("status").asString()).isEqualTo("CANCELLED_AWAITING_REFUND");
        assertThat(r.get("returnReceivedAt").isNull()).isFalse();
        assertThat(stock(a)).isEqualTo(9);
        assertThat(stock(b)).isEqualTo(10);
        assertThat(r.get("items").get(0).get("returnedQuantity").asInt()).isEqualTo(3);
        assertThat(r.get("items").get(0).get("restockedQuantity").asInt()).isEqualTo(2);
        assertThat(r.get("items").get(1).get("restockedQuantity").asInt()).isEqualTo(2);

        List<StockDelivery> logA = deliveries.findByProductIdOrderByIdAsc(a.getId());
        assertThat(logA).hasSize(1);
        assertThat(logA.getFirst().getSource()).isEqualTo(StockSource.RETURN);
        assertThat(logA.getFirst().getQuantity()).isEqualTo(2);

        // a repeated receive or cancel does not add stock twice
        assertError(adminPost(employee, id, "return-received", "{}", 409), "INVALID_STATUS_TRANSITION");
        assertError(adminPost(employee, id, "cancel", "{\"reason\":\"again\"}", 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(a)).isEqualTo(9);
        assertThat(stock(b)).isEqualTo(10);

        // 3. refund -> CANCELLED
        JsonNode done = adminPost(employee, id, "refund", "{\"amount\":50,\"reference\":\"REF-9\"}", 200);
        assertThat(done.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(done.get("refundAmount").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(done.get("history").findValuesAsString("status").stream().distinct().toList()).endsWith("RETURN_IN_TRANSIT",
                "CANCELLED_AWAITING_REFUND", "CANCELLED");
        assertError(adminPatch(employee, id, "return-shipment", "{\"returnTrackingNumber\":\"LATE\"}", 409),
                "INVALID_STATUS_TRANSITION");
    }

    @Test
    void returnReceivedWithoutBodyRestocksEverything() throws Exception {
        Product p = createProduct(unique("Full"), "10.00", 4);
        long id = placeGuest(p, 4).get("id").asLong();
        ship(employee, id);
        adminPost(employee, id, "cancel", "{\"reason\":\"x\"}", 200);
        assertThat(stock(p)).isZero();
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/admin/orders/" + id + "/return-received"), employee, null, 200);
        assertThat(stock(p)).isEqualTo(4);
    }

    @Test
    void deliveredOrderCannotBeCancelled() throws Exception {
        Product p = createProduct(unique("Done"), "10.00", 5);
        long id = placeGuest(p, 2).get("id").asLong();
        ship(employee, id);
        setStatus(employee, id, "DELIVERED", 200);
        assertError(adminPost(employee, id, "cancel", "{\"reason\":\"too late\"}", 409), "INVALID_STATUS_TRANSITION");
        assertThat(stock(p)).isEqualTo(3);
        assertThat(adminGet(employee, id).get("status").asString()).isEqualTo("DELIVERED");
    }

    @Test
    void returnedStockOfASoldOutPhasingOutProductPutsItBackOnSale() throws Exception {
        Product p = createProduct(unique("PhaseBack"), "10.00", 1);
        p.setStatus(com.store.product.ProductStatus.PHASING_OUT);
        productRepository.saveAndFlush(p);
        long id = placeGuest(p, 1).get("id").asLong();
        assertThat(productRepository.findById(p.getId()).orElseThrow().getStatus())
                .isEqualTo(com.store.product.ProductStatus.INACTIVE);
        adminPost(employee, id, "cancel", "{\"reason\":\"x\"}", 200);
        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertThat(after.getStock()).isEqualTo(1);
        assertThat(after.getStatus()).isEqualTo(com.store.product.ProductStatus.PHASING_OUT);
    }

    @Test
    void unknownOrderIs404() throws Exception {
        assertError(adminPost(employee, 999999999L, "mark-paid", null, 404), "NOT_FOUND");
        call(get("/api/admin/orders/999999999"), employee, null, 404);
    }
}
