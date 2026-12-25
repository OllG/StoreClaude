package com.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.store.user.AdminBootstrap;
import com.store.user.Role;
import com.store.user.User;
import com.store.user.UserRepository;
import com.store.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/** The first admin on an empty production database (its own context and database). */
@SpringBootTest(properties = {"app.bootstrap.admin-email=First.Admin@test.local",
        "app.bootstrap.admin-password=Bootstrap-pass-1"})
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class AdminBootstrapTest {

    @Autowired UserRepository users;
    @Autowired UserService service;
    @Autowired PasswordEncoder encoder;

    @Test
    void createsOneAdminWhoMustChangeThePassword() {
        assertThat(users.count()).isEqualTo(1);
        User admin = users.findByEmailIgnoreCase("first.admin@test.local").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isMustChangePassword()).isTrue();
        assertThat(encoder.matches("Bootstrap-pass-1", admin.getPasswordHash())).isTrue();

        // a later start with other values does nothing while an admin exists
        new AdminBootstrap(users, service, "second@test.local", "Another-pass-1").run(null);
        assertThat(users.count()).isEqualTo(1);
    }
}
