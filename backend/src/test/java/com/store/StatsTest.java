package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.store.order.Order;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import com.store.user.Role;
import com.store.user.ShipmentMethod;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * Backdated orders in 2020 (no other test touches that year). UTC buckets, weeks start on Monday.
 * Counted orders (total/cost): Mar 2 10:00 (100/40), Mar 2 23:30 (50/20), Mar 4 (200/80), Mar 9 00:00 (30/10),
 * Mar 31 23:59 (10/5), Apr 1 00:00 (70/20). Excluded: one order per cancellation status on Mar 3.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StatsTest extends AbstractIntegrationTest {

    @Autowired OrderRepository orders;

    @BeforeAll
    void insertOrders() {
        counted("2020-03-02T10:00:00Z", "100.00", "40.00", OrderStatus.DELIVERED);
        counted("2020-03-02T23:30:00Z", "50.00", "20.00", OrderStatus.IN_REALIZATION);
        counted("2020-03-04T12:00:00Z", "200.00", "80.00", OrderStatus.SHIPPED);
        counted("2020-03-09T00:00:00Z", "30.00", "10.00", OrderStatus.AWAITING_PAYMENT);
        counted("2020-03-31T23:59:00Z", "10.00", "5.00", OrderStatus.DELIVERED);
        counted("2020-04-01T00:00:00Z", "70.00", "20.00", OrderStatus.DELIVERED);
        for (OrderStatus s : OrderStatus.CANCELLATION_STATUSES) {
            counted("2020-03-03T09:00:00Z", "999.00", "1.00", s);
        }
    }

    private void counted(String at, String total, String cost, OrderStatus status) {
        Order o = new Order();
        o.setOrderNumber(unique("STAT"));
        o.setContactFirstName("S");
        o.setContactLastName("T");
        o.setContactEmail("stats@test.local");
        o.setShipmentMethod(ShipmentMethod.STORE_PICKUP);
        o.setPaymentMethod(com.store.order.PaymentMethod.BANK_TRANSFER);
        o.setStatus(status);
        o.setTotalAmount(new BigDecimal(total));
        o.setTotalCost(new BigDecimal(cost));
        o.setCreatedAt(Instant.parse(at));
        o.setUpdatedAt(Instant.parse(at));
        orders.saveAndFlush(o);
    }

    private JsonNode stats(String granularity, String from, String to) throws Exception {
        String body = mvc.perform(get("/api/admin/stats").param("granularity", granularity).param("from", from)
                        .param("to", to).header("Authorization", bearer(Role.MANAGER)))
                .andReturn().getResponse().getContentAsString();
        return parse(body);
    }

    private static JsonNode bucket(JsonNode stats, String period) {
        for (JsonNode b : stats.get("buckets")) {
            if (b.get("period").asString().equals(period)) {
                return b;
            }
        }
        throw new AssertionError("no bucket " + period);
    }

    private static void assertBucket(JsonNode b, long orders, String revenue, String income) {
        assertThat(b.get("orders").asLong()).isEqualTo(orders);
        assertThat(b.get("revenue").decimalValue()).isEqualByComparingTo(revenue);
        assertThat(b.get("income").decimalValue()).isEqualByComparingTo(income);
    }

    @Test
    void dayBucketsAreContinuousAndExcludeCancellations() throws Exception {
        JsonNode s = stats("DAY", "2020-03-01", "2020-04-30");
        assertThat(s.get("granularity").asString()).isEqualTo("DAY");
        assertThat(s.get("buckets")).hasSize(61);
        assertBucket(bucket(s, "2020-03-02"), 2, "150.00", "90.00");
        assertBucket(bucket(s, "2020-03-03"), 0, "0", "0"); // cancellation statuses excluded
        assertBucket(bucket(s, "2020-03-04"), 1, "200.00", "120.00");
        assertBucket(bucket(s, "2020-03-09"), 1, "30.00", "20.00");
        assertBucket(bucket(s, "2020-03-31"), 1, "10.00", "5.00");
        assertBucket(bucket(s, "2020-04-01"), 1, "70.00", "50.00");
        assertBucket(bucket(s, "2020-04-30"), 0, "0", "0");
        assertThat(s.get("totals").get("orders").asLong()).isEqualTo(6);
        assertThat(s.get("totals").get("revenue").decimalValue()).isEqualByComparingTo("460.00");
        assertThat(s.get("totals").get("income").decimalValue()).isEqualByComparingTo("285.00");
    }

    @Test
    void weekBucketsStartOnMonday() throws Exception {
        JsonNode s = stats("WEEK", "2020-03-01", "2020-04-30");
        // 2020-03-01 is a Sunday, so the first bucket is the week of Monday 2020-02-24
        assertThat(s.get("buckets").get(0).get("period").asString()).isEqualTo("2020-02-24");
        assertThat(s.get("buckets")).hasSize(10);
        assertBucket(bucket(s, "2020-02-24"), 0, "0", "0");
        assertBucket(bucket(s, "2020-03-02"), 3, "350.00", "210.00");
        assertBucket(bucket(s, "2020-03-09"), 1, "30.00", "20.00");
        assertBucket(bucket(s, "2020-03-30"), 2, "80.00", "55.00"); // Mar 31 + Apr 1 (UTC)
        assertThat(s.get("totals").get("orders").asLong()).isEqualTo(6);
    }

    @Test
    void monthBucketsUseUtcMonthBoundaries() throws Exception {
        JsonNode s = stats("MONTH", "2020-03-01", "2020-04-30");
        assertThat(s.get("buckets")).hasSize(2);
        assertBucket(bucket(s, "2020-03-01"), 5, "390.00", "235.00");
        assertBucket(bucket(s, "2020-04-01"), 1, "70.00", "50.00");
        assertThat(s.get("totals").get("revenue").decimalValue()).isEqualByComparingTo("460.00");
    }

    @Test
    void rangeIsInclusiveOfBothEndDates() throws Exception {
        JsonNode s = stats("DAY", "2020-03-02", "2020-03-02");
        assertThat(s.get("buckets")).hasSize(1);
        assertBucket(s.get("buckets").get(0), 2, "150.00", "90.00");
    }

    @Test
    void defaultsToTheLast30DaysAndValidatesInput() throws Exception {
        String manager = bearer(Role.MANAGER);
        JsonNode s = parse(mvc.perform(get("/api/admin/stats").header("Authorization", manager))
                .andReturn().getResponse().getContentAsString());
        assertThat(s.get("granularity").asString()).isEqualTo("DAY");
        assertThat(s.get("buckets")).hasSize(31);
        assertThat(mvc.perform(get("/api/admin/stats").param("from", "2020-05-01").param("to", "2020-04-01")
                .header("Authorization", manager)).andReturn().getResponse().getStatus()).isEqualTo(400);
        assertThat(mvc.perform(get("/api/admin/stats").param("granularity", "YEAR")
                .header("Authorization", manager)).andReturn().getResponse().getStatus()).isEqualTo(400);
    }
}
