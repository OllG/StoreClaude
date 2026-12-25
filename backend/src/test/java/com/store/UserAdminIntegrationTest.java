package com.store;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.store.user.Role;
import com.store.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class UserAdminIntegrationTest extends AbstractIntegrationTest {

    @Test
    void emailCorrectionToExistingEmailIsRejected() throws Exception {
        User a = createUser(Role.CUSTOMER);
        User b = createUser(Role.CUSTOMER);
        String employee = bearer(Role.EMPLOYEE);

        mvc.perform(patch("/api/admin/users/" + b.getId() + "/contact").header("Authorization", employee)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(a.getEmail().toUpperCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));

        String fresh = unique("fixed") + "@test.local";
        mvc.perform(patch("/api/admin/users/" + b.getId() + "/contact").header("Authorization", employee)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"phone\":\"999\"}".formatted(fresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(fresh))
                .andExpect(jsonPath("$.phone").value("999"));
        // keeping your own email is not a conflict
        mvc.perform(patch("/api/admin/users/" + b.getId() + "/contact").header("Authorization", employee)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"%s\"}".formatted(fresh)))
                .andExpect(status().isOk());
    }

    @Test
    void adminCreatesEmployeeWhoCanLogInAndIsNotAnAdmin() throws Exception {
        String admin = bearer(Role.ADMIN);
        String email = unique("new-staff") + "@test.local";
        mvc.perform(post("/api/admin/employees").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"New","lastName":"Staff","email":"%s","phone":"1","password":"Start-pass-1","role":"EMPLOYEE"}"""
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Start-pass-1\"}".formatted(email)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/admin/employees").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"X","lastName":"Y","email":"%s","password":"Start-pass-1","role":"CUSTOMER"}"""
                                .formatted(unique("c") + "@test.local")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void adminCannotChangeOwnRoleOrDeactivateSelfButCanOthers() throws Exception {
        User admin = createUser(Role.ADMIN);
        User other = createUser(Role.CUSTOMER);
        String auth = bearer(admin);

        mvc.perform(patch("/api/admin/users/" + admin.getId() + "/role").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(patch("/api/admin/users/" + admin.getId() + "/active").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/users/" + other.getId() + "/role").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.mustChangePassword").value(true));
        mvc.perform(patch("/api/admin/users/" + other.getId() + "/active").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void customerManagesAddressesAndDefaultMoves() throws Exception {
        User u = createUser(Role.CUSTOMER);
        String auth = bearer(u);
        String addr = "{\"label\":\"%s\",\"street\":\"S 1\",\"city\":\"C\",\"postalCode\":\"00-001\",\"country\":\"PL\",\"isDefault\":%s}";
        mvc.perform(post("/api/me/addresses").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(addr.formatted("home", false)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true));
        mvc.perform(post("/api/me/addresses").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(addr.formatted("work", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true));
        mvc.perform(get("/api/me/addresses").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].label").value("home"))
                .andExpect(jsonPath("$[0].isDefault").value(false))
                .andExpect(jsonPath("$[1].isDefault").value(true));

        // another user cannot touch it; staff can see it through the admin API
        String otherAuth = bearer(Role.CUSTOMER);
        mvc.perform(put("/api/me/addresses/1").header("Authorization", otherAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(addr.formatted("x", false)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/users/" + u.getId()).header("Authorization", bearer(Role.EMPLOYEE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addresses.length()").value(2))
                .andExpect(jsonPath("$.orders.length()").value(0));
    }

    @Test
    void onlyAdminsCanSeeOrEditStaffAccounts() throws Exception {
        User staff = createUser(Role.MANAGER);
        String addr = "{\"street\":\"S 1\",\"city\":\"C\",\"postalCode\":\"00-001\",\"country\":\"PL\"}";
        String base = "/api/admin/users/" + staff.getId();
        String admin = bearer(Role.ADMIN);
        String created = mvc.perform(post(base + "/addresses").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(addr))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long addressId = parse(created).get("id").asLong();

        for (Role role : new Role[]{Role.EMPLOYEE, Role.MANAGER}) {
            String auth = bearer(role);
            for (var request : java.util.List.of(
                    get(base),
                    get(base + "/addresses"),
                    patch(base + "/contact").content("{\"phone\":\"1\"}"),
                    post(base + "/addresses").content(addr),
                    put(base + "/addresses/" + addressId).content(addr),
                    delete(base + "/addresses/" + addressId))) {
                mvc.perform(request.header("Authorization", auth).contentType(MediaType.APPLICATION_JSON))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }
        mvc.perform(patch(base + "/contact").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"1\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete(base + "/addresses/" + addressId).header("Authorization", admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void profileUpdateStoresShipmentPreference() throws Exception {
        User u = createUser(Role.CUSTOMER);
        mvc.perform(put("/api/me").header("Authorization", bearer(u)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"A","lastName":"B","phone":"5","preferredShipmentMethod":"PARCEL_LOCKER","lastParcelLockerCode":"WAW01M"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredShipmentMethod").value("PARCEL_LOCKER"))
                .andExpect(jsonPath("$.lastParcelLockerCode").value("WAW01M"));
    }
}
