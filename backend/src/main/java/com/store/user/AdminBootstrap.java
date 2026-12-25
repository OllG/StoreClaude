package com.store.user;

import com.store.common.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin outside the dev profile, from ADMIN_EMAIL and ADMIN_PASSWORD, only while there is no
 * admin at all. The password must be changed at the first login, so the value in the environment stops working.
 */
@Component
@Profile("!dev")
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final UserService service;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository users, UserService service,
                          @Value("${app.bootstrap.admin-email:}") String email,
                          @Value("${app.bootstrap.admin-password:}") String password) {
        this.users = users;
        this.service = service;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            log.warn("There is no admin account. Set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create one");
            return;
        }
        PasswordPolicy.validate(password, Role.ADMIN);
        service.createStaff(null, new CreateEmployeeRequest("Store", "Admin", email, "", password, Role.ADMIN));
        log.info("Created the first admin account; its password must be changed at the first login");
    }
}
