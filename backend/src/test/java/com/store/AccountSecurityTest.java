package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.store.auth.LoginThrottle;
import com.store.common.ApiException;
import com.store.common.SettableClock;
import com.store.product.Product;
import com.store.user.Role;
import com.store.user.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Password rules and changes, sessions, login throttling, staff privacy and the audit log. */
class AccountSecurityTest extends AbstractOrderTest {

    private static final String GOOD = "New-Passw0rd-1";

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    private JsonNode login(String email, String password, String ip, int expected) throws Exception {
        return call(post("/api/auth/login").header("X-Real-IP", ip), null,
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password), expected);
    }

    private JsonNode register(String password, int expected) throws Exception {
        return call(post("/api/auth/register"), null,
                "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"%s\",\"phone\":\"1\",\"password\":\"%s\"}"
                        .formatted(unique("reg") + "@test.local", password), expected);
    }

    private JsonNode changePassword(String auth, String current, String next, int expected) throws Exception {
        return call(put("/api/me/password"), auth,
                "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next), expected);
    }

    private List<String> auditActions(String type, long id) {
        return jdbc.queryForList("select action from audit_log where target_type = ? and target_id = ? order by id",
                String.class, type, id);
    }

    // ---- rules ----

    @Test
    void customerPasswordRules() throws Exception {
        for (String weak : List.of("Short1a", "Aa1" + "x".repeat(70), "Aa1" + "ż".repeat(35))) {
            assertError(register(weak, 400), "WEAK_PASSWORD");
        }
        register("alllowercase", 201); // mixed characters are required of staff only
        register("Aa1" + "x".repeat(69), 201);
    }

    @Test
    void staffPasswordNeedsTwelveCharacters() throws Exception {
        String admin = bearer(Role.ADMIN);
        String body = "{\"firstName\":\"N\",\"lastName\":\"S\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"EMPLOYEE\"}";
        String email = unique("staff") + "@test.local";
        assertError(call(post("/api/admin/employees"), admin, body.formatted(email, "Eleven-ch1x"), 400), "WEAK_PASSWORD");
        assertError(call(post("/api/admin/employees"), admin, body.formatted(email, "twelve-lowercase"), 400), "WEAK_PASSWORD");
        call(post("/api/admin/employees"), admin, body.formatted(email, "Twelve-chr1x"), 201);
    }

    // ---- change, reset, sessions ----

    @Test
    void changingThePasswordEndsOldSessionsAndNeedsTheCurrentOne() throws Exception {
        User u = createUser(Role.CUSTOMER);
        String old = bearer(u);
        assertError(changePassword(old, "wrong", GOOD, 400), "BAD_REQUEST");
        assertError(changePassword(old, "secret", "weak", 400), "WEAK_PASSWORD");
        String fresh = "Bearer " + changePassword(old, "secret", GOOD, 200).get("token").asString();

        call(get("/api/me"), old, null, 401);
        call(get("/api/me"), fresh, null, 200);
        assertError(changePassword(fresh, GOOD, GOOD, 400), "BAD_REQUEST");
        login(u.getEmail(), "secret", "10.0.0.1", 401);
        login(u.getEmail(), GOOD, "10.0.0.1", 200);
        assertThat(auditActions("USER", u.getId())).containsExactly("PASSWORD_CHANGED");
    }

    @Test
    void newEmployeeCanOnlyChangeThePasswordFirst() throws Exception {
        String email = unique("fresh") + "@test.local";
        JsonNode created = call(post("/api/admin/employees"), bearer(Role.ADMIN),
                "{\"firstName\":\"N\",\"lastName\":\"S\",\"email\":\"%s\",\"password\":\"Start-pass-1\",\"role\":\"EMPLOYEE\"}"
                        .formatted(email), 201);
        assertThat(auditActions("USER", created.get("id").asLong())).containsExactly("STAFF_CREATED");
        JsonNode session = login(email, "Start-pass-1", "10.0.0.2", 200);
        assertThat(session.get("user").get("mustChangePassword").asBoolean()).isTrue();
        String auth = "Bearer " + session.get("token").asString();

        for (var blocked : List.of(get("/api/admin/orders"), get("/api/me/orders"), put("/api/me"), get("/api/me/"),
                delete("/api/me/addresses/1"))) {
            assertError(call(blocked, auth, "{}", 403), "PASSWORD_CHANGE_REQUIRED");
        }
        call(get("/api/me"), auth, null, 200);
        call(get("/api/products"), auth, null, 200);

        JsonNode changed = changePassword(auth, "Start-pass-1", GOOD, 200);
        assertThat(changed.get("user").get("mustChangePassword").asBoolean()).isFalse();
        call(get("/api/admin/orders"), "Bearer " + changed.get("token").asString(), null, 200);
    }

    @Test
    void adminResetEndsSessionsAndForcesAChange() throws Exception {
        User u = createUser(Role.CUSTOMER);
        User admin = createUser(Role.ADMIN);
        String old = bearer(u);
        String path = "/api/admin/users/" + u.getId() + "/reset-password";
        call(post(path), bearer(Role.MANAGER), "{\"password\":\"" + GOOD + "\"}", 403);
        assertError(call(post(path), bearer(admin), "{\"password\":\"weak\"}", 400), "WEAK_PASSWORD");
        call(post(path), bearer(admin), "{\"password\":\"" + GOOD + "\"}", 200);
        call(get("/api/me"), old, null, 401);
        assertThat(login(u.getEmail(), GOOD, "10.0.0.3", 200).get("user").get("mustChangePassword").asBoolean()).isTrue();
        call(post("/api/admin/users/" + admin.getId() + "/reset-password"), bearer(admin),
                "{\"password\":\"" + GOOD + "\"}", 400);
        assertThat(auditActions("USER", u.getId())).containsExactly("PASSWORD_RESET");
    }

    @Test
    void tokensFromBeforeADeactivationStayDeadAfterReactivation() throws Exception {
        User u = createUser(Role.CUSTOMER);
        String old = bearer(u);
        String admin = bearer(Role.ADMIN);
        String path = "/api/admin/users/" + u.getId() + "/active";
        call(patch(path), admin, "{\"active\":false}", 200);
        call(patch(path), admin, "{\"active\":true}", 200);
        call(get("/api/me"), old, null, 401);
        assertThat(auditActions("USER", u.getId())).containsExactly("DEACTIVATED", "ACTIVATED");
    }

    @Test
    void staffTokensAreShorterThanCustomerTokens() {
        assertThat(lifetime(Role.CUSTOMER)).isEqualTo(Duration.ofHours(24));
        assertThat(lifetime(Role.EMPLOYEE)).isEqualTo(Duration.ofHours(8));
        assertThat(lifetime(Role.ADMIN)).isEqualTo(Duration.ofHours(8));
    }

    private Duration lifetime(Role role) {
        String payload = jwtService.generate(createUser(role)).split("\\.")[1];
        JsonNode claims = parse(new String(Base64.getUrlDecoder().decode(payload)));
        return Duration.ofSeconds(claims.get("exp").asLong() - claims.get("iat").asLong());
    }

    // ---- throttle ----

    @Test
    void repeatedFailuresBlockThisAddressOnlyAndAlsoForUnknownEmails() throws Exception {
        User u = createUser(Role.EMPLOYEE);
        for (String email : List.of(u.getEmail(), unique("nobody") + "@test.local")) {
            for (int i = 0; i < 5; i++) {
                assertError(login(email, "wrong", "10.1.0.1", 401), "BAD_CREDENTIALS");
            }
            assertError(login(email.toUpperCase(), "secret", "10.1.0.1", 429), "TOO_MANY_ATTEMPTS");
        }
        login(u.getEmail(), "secret", "10.1.0.2", 200);
    }

    @Test
    void waitGrowsAndExpiresAndManyAddressesAreLimitedToo() {
        SettableClock time = new SettableClock();
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        time.setFixed(t);
        LoginThrottle throttle = new LoginThrottle(time);
        for (int i = 0; i < 5; i++) {
            throttle.check("a", "1");
            throttle.failed("a", "1");
        }
        assertThat(blocked(throttle, "a", "1")).isTrue();
        time.setFixed(t = t.plusSeconds(61));
        assertThat(blocked(throttle, "a", "1")).isFalse();
        throttle.failed("a", "1");
        time.setFixed(t = t.plusSeconds(61));
        assertThat(blocked(throttle, "a", "1")).as("second wait is longer").isTrue();
        time.setFixed(t = t.plusSeconds(60));
        assertThat(blocked(throttle, "a", "1")).isFalse();

        for (int i = 0; i < 30; i++) {
            throttle.failed("b", "ip" + i);
        }
        assertThat(blocked(throttle, "b", "unseen")).isTrue();
        throttle.failed("b", "late"); // had passed check() before the block started
        assertThat(blocked(throttle, "b", "unseen")).as("a late failure keeps the block").isTrue();
        time.setFixed(t.plus(Duration.ofMinutes(6)));
        assertThat(blocked(throttle, "b", "unseen")).isFalse();
    }

    @Test
    void oneIpv6NetworkCountsAsOneVisitor() {
        LoginThrottle throttle = new LoginThrottle(new SettableClock());
        for (int i = 1; i <= 5; i++) {
            throttle.failed("c", "2001:db8:1:2::" + i);
        }
        assertThat(blocked(throttle, "c", "2001:db8:1:2:a:b:c:d")).isTrue();
        assertThat(blocked(throttle, "c", "2001:db8:1:3::1")).isFalse();
    }

    @Test
    void lookAlikeLettersDoNotReachAnAccount() throws Exception {
        User u = createUser(Role.CUSTOMER);
        login(u.getEmail().toUpperCase(), "secret", "10.9.0.1", 200);
        login(u.getEmail().replace("test.local", "te\u017ft.local"), "secret", "10.9.0.1", 401);
    }

    /** The profile change has already read the account when the admin deactivates it, and is saved afterwards. */
    @Test
    void aProfileChangeInProgressDoesNotUndoADeactivation() throws Exception {
        User u = createUser(Role.EMPLOYEE);
        String token = bearer(u);
        String admin = bearer(Role.ADMIN);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            User stale = userRepository.findById(u.getId()).orElseThrow();
            try (var pool = Executors.newSingleThreadExecutor()) {
                pool.submit(() -> call(patch("/api/admin/users/" + u.getId() + "/active"), admin,
                        "{\"active\":false}", 200)).get();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            stale.setPhone("999");
        });
        User after = userRepository.findById(u.getId()).orElseThrow();
        assertThat(after.getPhone()).isEqualTo("999");
        assertThat(after.isActive()).isFalse();
        assertThat(after.getTokenVersion()).isEqualTo(1);
        call(get("/api/me"), token, null, 401);
    }

    private static boolean blocked(LoginThrottle throttle, String email, String ip) {
        try {
            throttle.check(email, ip);
            return false;
        } catch (ApiException e) {
            return true;
        }
    }

    // ---- staff privacy, audit, defaults ----

    @Test
    void onlyAdminsFindStaffAccounts() throws Exception {
        User staff = createUser(Role.MANAGER);
        for (Role role : List.of(Role.EMPLOYEE, Role.MANAGER)) {
            for (String filter : List.of("", "MANAGER")) {
                JsonNode page = call(get("/api/admin/users").param("q", staff.getEmail()).param("role", filter),
                        bearer(role), null, 200);
                assertThat(page.get("totalElements").asInt()).isZero();
            }
        }
        JsonNode page = call(get("/api/admin/users").param("q", staff.getEmail()), bearer(Role.ADMIN), null, 200);
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
    }

    @Test
    void staffChangesAreAuditedWithActorAndValues() throws Exception {
        User customer = createUser(Role.CUSTOMER);
        User employee = createUser(Role.EMPLOYEE);
        String fresh = unique("moved") + "@test.local";
        call(patch("/api/admin/users/" + customer.getId() + "/contact"), bearer(employee),
                "{\"email\":\"" + fresh + "\"}", 200);
        var row = jdbc.queryForMap("select actor_id, action, details from audit_log where target_type = 'USER' "
                + "and target_id = ?", customer.getId());
        assertThat(row.get("actor_id")).isEqualTo(employee.getId());
        assertThat(row.get("action")).isEqualTo("CONTACT_CHANGED");
        assertThat((String) row.get("details")).contains(customer.getEmail(), fresh);
        // a rejected change leaves no row
        call(patch("/api/admin/users/" + customer.getId() + "/contact"), bearer(employee),
                "{\"email\":\"" + employee.getEmail() + "\"}", 409);
        assertThat(auditActions("USER", customer.getId())).hasSize(1);

        Product p = createProduct(unique("Audit"), "10.00", 1);
        String manager = bearer(Role.MANAGER);
        call(patch("/api/admin/products/" + p.getId() + "/price"), manager, "{\"regularPrice\":12.5}", 200);
        call(patch("/api/admin/products/" + p.getId() + "/status"), manager, "{\"status\":\"INACTIVE\"}", 200);
        assertThat(auditActions("PRODUCT", p.getId())).containsExactly("PRICE_CHANGED", "PRODUCT_STATUS_CHANGED");
    }

    @Test
    void auditKeepsOldAndNewDeliveryAddressesAndProductFields() throws Exception {
        String employee = bearer(Role.EMPLOYEE);
        User customer = createUser(Role.CUSTOMER);
        String url = "/api/admin/users/" + customer.getId() + "/addresses";
        String address = "{\"label\":\"Home\",\"street\":\"%s\",\"city\":\"X\",\"postalCode\":\"1\",\"country\":\"PL\"}";
        long addressId = call(post(url), employee, address.formatted("Old 1"), 201).get("id").asLong();
        call(put(url + "/" + addressId), employee, address.formatted("New 2"), 200);
        assertThat(lastDetails("USER", customer.getId())).contains("Old 1", " -> ", "New 2");

        Product p = createProduct(unique("Audit"), "10.00", 5);
        long orderId = placeGuest(p, 1).get("id").asLong();
        adminPatch(employee, orderId, "contact", "{\"contact\":{\"firstName\":\"A\",\"lastName\":\"B\","
                + "\"email\":\"moved@test.local\",\"phone\":\"1\"},\"address\":{\"street\":\"Elsewhere 9\","
                + "\"city\":\"X\",\"postalCode\":\"1\",\"country\":\"PL\"}}", 200);
        String oldStreet = json.readTree(ADDRESS).get("street").asString();
        assertThat(lastDetails("ORDER", orderId)).contains(oldStreet, " -> ", "Elsewhere 9", "moved@test.local");

        call(put("/api/admin/products/" + p.getId()), bearer(Role.MANAGER), ("{\"name\":\"%s\",\"description\":\"Fresh\","
                + "\"imageUrl\":\"\",\"categories\":[\"other\"],\"regularPrice\":10,\"costPrice\":1,\"lowStockThreshold\":5}")
                .formatted(p.getName()), 200);
        assertThat(lastDetails("PRODUCT", p.getId())).contains("categories:  -> other", "-> Fresh")
                .doesNotContain("price:");
    }

    private String lastDetails(String type, long id) {
        return jdbc.queryForObject("select details from audit_log where target_type = ? and target_id = ? "
                + "order by id desc limit 1", String.class, type, id);
    }

    @Test
    void apiDocsAreOffOutsideDev() throws Exception {
        for (String path : List.of("/v3/api-docs", "/swagger-ui/index.html")) {
            assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).as(path).isEqualTo(404);
        }
    }
}
