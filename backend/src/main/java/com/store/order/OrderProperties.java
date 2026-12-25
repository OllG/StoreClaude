package com.store.order;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** How long an unpaid order holds its stock before it is cancelled automatically. */
@ConfigurationProperties("app.orders")
public record OrderProperties(@DefaultValue("24h") Duration paymentExpiry) {
}
