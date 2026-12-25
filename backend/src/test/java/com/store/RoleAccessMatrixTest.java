package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.store.user.Role;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Role access matrix. To cover a new protected endpoint, add one line to {@link #endpoints()}:
 * the lowest role that may call it. For every endpoint the test checks that an anonymous call gets 401, every
 * lower role gets 403, and the minimum role and all higher ones are NOT rejected with 401/403 (the call may
 * still return 400/404 because ids and bodies here are dummies).
 */
class RoleAccessMatrixTest extends AbstractIntegrationTest {

    record Endpoint(HttpMethod method, String path, String body, Role minRole) {
        @Override
        public String toString() {
            return method + " " + path + " (" + minRole + ")";
        }
    }

    private static Endpoint e(HttpMethod m, String path, Role min) {
        return new Endpoint(m, path, "{}", min);
    }

    static List<Endpoint> endpoints() {
        return List.of(
                // customer (any logged-in user)
                e(HttpMethod.GET, "/api/me", Role.CUSTOMER),
                e(HttpMethod.PUT, "/api/me", Role.CUSTOMER),
                e(HttpMethod.PUT, "/api/me/password", Role.CUSTOMER),
                e(HttpMethod.GET, "/api/me/addresses", Role.CUSTOMER),
                e(HttpMethod.POST, "/api/me/addresses", Role.CUSTOMER),
                e(HttpMethod.PUT, "/api/me/addresses/999999", Role.CUSTOMER),
                e(HttpMethod.DELETE, "/api/me/addresses/999999", Role.CUSTOMER),
                e(HttpMethod.GET, "/api/me/orders", Role.CUSTOMER),
                e(HttpMethod.POST, "/api/me/orders/999999/cancel", Role.CUSTOMER),
                e(HttpMethod.GET, "/api/me/cart", Role.CUSTOMER),
                e(HttpMethod.PUT, "/api/me/cart", Role.CUSTOMER),
                e(HttpMethod.GET, "/api/admin/categories", Role.MANAGER),
                e(HttpMethod.POST, "/api/admin/categories", Role.MANAGER),
                e(HttpMethod.PUT, "/api/admin/categories/999999", Role.MANAGER),
                e(HttpMethod.DELETE, "/api/admin/categories/999999", Role.MANAGER),
                e(HttpMethod.POST, "/api/me/orders/999999/return", Role.CUSTOMER),
                e(HttpMethod.POST, "/api/me/orders/999999/test-advance", Role.CUSTOMER),
                e(HttpMethod.POST, "/api/me/orders/999999/confirm-delivery", Role.CUSTOMER),
                // employee
                e(HttpMethod.GET, "/api/admin/users", Role.EMPLOYEE),
                e(HttpMethod.GET, "/api/admin/users/999999", Role.EMPLOYEE),
                e(HttpMethod.PATCH, "/api/admin/users/999999/contact", Role.EMPLOYEE),
                e(HttpMethod.GET, "/api/admin/users/999999/addresses", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/users/999999/addresses", Role.EMPLOYEE),
                e(HttpMethod.PUT, "/api/admin/users/999999/addresses/1", Role.EMPLOYEE),
                e(HttpMethod.DELETE, "/api/admin/users/999999/addresses/1", Role.EMPLOYEE),
                e(HttpMethod.GET, "/api/admin/products", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/products/999999/restock", Role.EMPLOYEE),
                e(HttpMethod.GET, "/api/admin/orders", Role.EMPLOYEE),
                e(HttpMethod.GET, "/api/admin/orders/999999", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/orders/999999/mark-paid", Role.EMPLOYEE),
                e(HttpMethod.PATCH, "/api/admin/orders/999999/status", Role.EMPLOYEE),
                e(HttpMethod.PATCH, "/api/admin/orders/999999/shipment", Role.EMPLOYEE),
                e(HttpMethod.PATCH, "/api/admin/orders/999999/contact", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/orders/999999/cancel", Role.EMPLOYEE),
                e(HttpMethod.PATCH, "/api/admin/orders/999999/return-shipment", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/orders/999999/return-received", Role.EMPLOYEE),
                e(HttpMethod.POST, "/api/admin/orders/999999/refund", Role.EMPLOYEE),
                // manager
                e(HttpMethod.POST, "/api/admin/products", Role.MANAGER),
                e(HttpMethod.PUT, "/api/admin/products/999999", Role.MANAGER),
                e(HttpMethod.PATCH, "/api/admin/products/999999/status", Role.MANAGER),
                e(HttpMethod.PATCH, "/api/admin/products/999999/price", Role.MANAGER),
                e(HttpMethod.GET, "/api/admin/discounts", Role.MANAGER),
                e(HttpMethod.POST, "/api/admin/discounts", Role.MANAGER),
                e(HttpMethod.PUT, "/api/admin/discounts/999999", Role.MANAGER),
                e(HttpMethod.DELETE, "/api/admin/discounts/999999", Role.MANAGER),
                e(HttpMethod.GET, "/api/admin/stats", Role.MANAGER),
                // admin
                e(HttpMethod.GET, "/api/admin/settings/order-limits", Role.ADMIN),
                e(HttpMethod.PUT, "/api/admin/settings/order-limits", Role.ADMIN),
                e(HttpMethod.POST, "/api/admin/employees", Role.ADMIN),
                e(HttpMethod.POST, "/api/admin/users/999999/reset-password", Role.ADMIN),
                e(HttpMethod.PATCH, "/api/admin/users/999999/role", Role.ADMIN),
                e(HttpMethod.PATCH, "/api/admin/users/999999/active", Role.ADMIN));
    }

    static Stream<Endpoint> endpointStream() {
        return endpoints().stream();
    }

    private MockHttpServletRequestBuilder build(Endpoint ep, String bearer) {
        return withAuth(request(ep.method(), ep.path()).contentType(MediaType.APPLICATION_JSON).content(ep.body()),
                bearer);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("endpointStream")
    void anonymousGets401(Endpoint ep) throws Exception {
        assertThat(mvc.perform(build(ep, null)).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("endpointStream")
    void lowerRolesGet403(Endpoint ep) throws Exception {
        for (Role role : Role.values()) {
            if (role.ordinal() < ep.minRole().ordinal()) {
                assertThat(mvc.perform(build(ep, bearer(role))).andReturn().getResponse().getStatus())
                        .as("%s as %s", ep, role).isEqualTo(403);
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("endpointStream")
    void sufficientRolesAreNotRejected(Endpoint ep) throws Exception {
        for (Role role : Role.values()) {
            if (role.ordinal() >= ep.minRole().ordinal()) {
                assertThat(mvc.perform(build(ep, bearer(role))).andReturn().getResponse().getStatus())
                        .as("%s as %s", ep, role).isNotIn(401, 403);
            }
        }
    }

    @Test
    void publicEndpointsNeedNoToken() throws Exception {
        for (String path : Arrays.asList("/api/products", "/api/products/categories", "/api/home")) {
            assertThat(mvc.perform(request(HttpMethod.GET, path)).andReturn().getResponse().getStatus())
                    .as(path).isEqualTo(200);
        }
    }
}
