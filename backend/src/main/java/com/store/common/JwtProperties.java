package com.store.common;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration expiration, Duration staffExpiration) {

    public JwtProperties {
        if (expiration == null) {
            expiration = Duration.ofHours(24);
        }
        if (staffExpiration == null) {
            staffExpiration = Duration.ofHours(8);
        }
    }
}
