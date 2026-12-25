package com.store;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Shared Postgres 17 container for integration tests. Import with @Import. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17");
    }

    /** Orders and registrations are limited per visitor address, so each comes from its own unless it sets X-Real-IP. */
    @Bean
    MockMvcBuilderCustomizer oneAddressPerOrder() {
        AtomicInteger next = new AtomicInteger();
        return builder -> builder.defaultRequest(get("/").with(request -> {
            if ("/api/orders".equals(request.getRequestURI()) || "/api/auth/register".equals(request.getRequestURI())) {
                int n = next.incrementAndGet();
                request.setRemoteAddr("10.%d.%d.%d".formatted(n >> 16 & 255, n >> 8 & 255, n & 255));
            }
            return request;
        }));
    }

    /** Records messages instead of sending them. */
    @Bean
    RecordingMailSender mailSender() {
        return new RecordingMailSender();
    }
}
