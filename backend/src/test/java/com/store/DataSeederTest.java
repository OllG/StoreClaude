package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.order.Order;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import com.store.product.ProductStatus;
import com.store.user.Role;
import com.store.user.ShipmentMethod;
import com.store.user.User;
import com.store.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs the dev seeder against its own fresh Postgres container (the "dev" profile makes this a separate
 * Spring context from the other integration tests).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles({"test", "dev"})
class DataSeederTest {

    static final Map<String, String> ACCOUNTS = Map.of(
            "owner@store.local", "owner123",
            "manager@store.local", "manager123",
            "anna.employee@store.local", "anna123",
            "piotr.employee@store.local", "piotr123",
            "jan.kowalski@example.com", "jan123",
            "katarzyna.wisniewska@example.com", "katarzyna123",
            "michal.zielinski@example.com", "michal123");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;

    private JsonNode login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    @Test
    void createsTheDocumentedAccountsWithBcryptHashesAndWorkingLogins() throws Exception {
        assertThat(users.count()).isEqualTo(ACCOUNTS.size());
        Map<String, Role> expectedRoles = Map.of(
                "owner@store.local", Role.ADMIN, "manager@store.local", Role.MANAGER,
                "anna.employee@store.local", Role.EMPLOYEE, "piotr.employee@store.local", Role.EMPLOYEE,
                "jan.kowalski@example.com", Role.CUSTOMER, "katarzyna.wisniewska@example.com", Role.CUSTOMER,
                "michal.zielinski@example.com", Role.CUSTOMER);
        for (var e : ACCOUNTS.entrySet()) {
            User u = users.findByEmailIgnoreCase(e.getKey()).orElseThrow();
            assertThat(u.getRole()).as(e.getKey()).isEqualTo(expectedRoles.get(e.getKey()));
            assertThat(u.getPasswordHash()).as(e.getKey()).matches("^\\$2[aby]\\$.{56}$").isNotEqualTo(e.getValue());
            JsonNode res = login(e.getKey(), e.getValue());
            assertThat(res.get("token").asString()).as(e.getKey()).isNotBlank();
            assertThat(res.get("user").get("role").asString()).isEqualTo(expectedRoles.get(e.getKey()).name());
        }
        assertThat(login("owner@store.local", "wrong").get("code").asString()).isEqualTo("BAD_CREDENTIALS");
    }

    @Test
    void createsTheDocumentedOrders() {
        List<Order> all = orders.findAll();
        assertThat(all).hasSize(17);
        assertThat(all).extracting(Order::getOrderNumber).allMatch(n -> n.matches("ST-\\d{4}-\\d{6}"));
        assertThat(all.stream().map(o -> o.getOrderNumber().substring(8)).sorted().toList())
                .containsExactly("000001", "000002", "000003", "000004", "000005", "000006", "000007", "000008",
                        "000009", "000010", "000011", "000012", "000013", "000014", "000015", "000016", "000017");

        Map<String, List<Order>> byEmail = all.stream().collect(Collectors.groupingBy(Order::getContactEmail));
        // customer 1: 2 DELIVERED + 1 SHIPPED with tracking, parcel locker
        assertThat(statuses(byEmail, "jan.kowalski@example.com"))
                .containsExactlyInAnyOrder(OrderStatus.DELIVERED, OrderStatus.DELIVERED, OrderStatus.SHIPPED);
        assertThat(byEmail.get("jan.kowalski@example.com")).allSatisfy(o -> {
            assertThat(o.getUser()).isNotNull();
            assertThat(o.getShipmentMethod()).isEqualTo(ShipmentMethod.PARCEL_LOCKER);
            if (o.getStatus() == OrderStatus.SHIPPED) {
                assertThat(o.getTrackingNumber()).isNotBlank();
            }
        });
        User jan = users.findByEmailIgnoreCase("jan.kowalski@example.com").orElseThrow();
        assertThat(jan.getPreferredShipmentMethod()).isEqualTo(ShipmentMethod.PARCEL_LOCKER);
        assertThat(jan.getLastParcelLockerCode()).isEqualTo("KRA01M");
        // customer 2: 2 DELIVERED by courier
        assertThat(statuses(byEmail, "katarzyna.wisniewska@example.com"))
                .containsExactly(OrderStatus.DELIVERED, OrderStatus.DELIVERED);
        // customer 3: 1 IN_REALIZATION
        assertThat(statuses(byEmail, "michal.zielinski@example.com")).containsExactly(OrderStatus.IN_REALIZATION);
        // guests (different emails, no user)
        assertThat(statuses(byEmail, "tomasz.lewandowski@example.pl")).containsExactly(OrderStatus.DELIVERED);
        assertThat(statuses(byEmail, "ewa.dabrowska@example.pl")).containsExactly(OrderStatus.SHIPPED);
        assertThat(byEmail.get("ewa.dabrowska@example.pl").getFirst().getTrackingNumber()).isNotBlank();
        assertThat(statuses(byEmail, "pawel.wojcik@example.pl")).containsExactly(OrderStatus.AWAITING_PAYMENT);
        assertThat(byEmail.get("pawel.wojcik@example.pl").getFirst().getUser()).isNull();

        long delivered = all.stream().filter(o -> o.getStatus() == OrderStatus.DELIVERED).count();
        assertThat(delivered).isEqualTo(13); // 4 required customer orders, 1 required guest, 8 extra guests
    }

    private static List<OrderStatus> statuses(Map<String, List<Order>> byEmail, String email) {
        return byEmail.get(email).stream().map(Order::getStatus).toList();
    }

    @Test
    void ordersAreBackdatedOverSixtyDaysWithConsistentHistory() {
        Instant now = Instant.now();
        List<Order> all = orders.findAll();
        Instant oldest = all.stream().map(Order::getCreatedAt).min(Instant::compareTo).orElseThrow();
        Instant newest = all.stream().map(Order::getCreatedAt).max(Instant::compareTo).orElseThrow();
        assertThat(Duration.between(oldest, now).toDays()).isBetween(55L, 62L);
        assertThat(Duration.between(newest, now).toDays()).isLessThanOrEqualTo(2);
        for (Order o : all) {
            assertThat(o.getCreatedAt()).isBefore(now);
            if (o.getPaidAt() != null) {
                assertThat(o.getPaidAt()).isAfter(o.getCreatedAt());
            }
        }
    }

    @Test
    void productsCoverTheDocumentedCases() throws Exception {
        String body = mvc.perform(get("/api/home")).andReturn().getResponse().getContentAsString();
        JsonNode home = json.readTree(body);
        assertThat(home.get("discounted")).hasSize(3);
        assertThat(home.get("popular")).isNotEmpty();

        String owner = "Bearer " + login("owner@store.local", "owner123").get("token").asString();
        JsonNode products = json.readTree(mvc.perform(get("/api/admin/products").param("size", "100")
                .header("Authorization", owner)).andReturn().getResponse().getContentAsString());
        assertThat(products.get("totalElements").asInt()).isBetween(14, 18);
        List<JsonNode> list = new java.util.ArrayList<>();
        products.get("content").forEach(list::add);
        assertThat(list).anyMatch(p -> p.get("stockState").asString().equals("LOW"));
        assertThat(list).anyMatch(p -> p.get("stockState").asString().equals("OUT"));
        assertThat(list).filteredOn(p -> p.get("status").asString().equals(ProductStatus.PHASING_OUT.name())).hasSize(1);
        assertThat(list).filteredOn(p -> p.get("status").asString().equals(ProductStatus.INACTIVE.name())).hasSize(1);
        assertThat(list).allMatch(p -> p.get("imageUrl").asString().startsWith("https://picsum.photos/seed/"));
    }

    @Test
    void statsHaveDataForTheCharts() throws Exception {
        String manager = "Bearer " + login("manager@store.local", "manager123").get("token").asString();
        JsonNode stats = json.readTree(mvc.perform(get("/api/admin/stats").param("granularity", "MONTH")
                        .param("from", java.time.LocalDate.now().minusDays(70).toString())
                        .param("to", java.time.LocalDate.now().toString())
                        .header("Authorization", manager)).andReturn().getResponse().getContentAsString());
        assertThat(stats.get("totals").get("orders").asInt()).isEqualTo(17);
        assertThat(stats.get("totals").get("revenue").decimalValue().signum()).isPositive();
        assertThat(stats.get("totals").get("income").decimalValue()).isLessThan(stats.get("totals").get("revenue").decimalValue());
    }
}
