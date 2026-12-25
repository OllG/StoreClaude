package com.store.order;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cancels orders whose payment deadline has passed, so abandoned or fake orders do not hold stock forever. */
@Component
@ConditionalOnProperty(name = "app.orders.expiry-job-enabled", matchIfMissing = true)
public class UnpaidOrderExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(UnpaidOrderExpiryJob.class);

    private final OrderRepository orders;
    private final OrderService service;
    private final Clock clock;

    public UnpaidOrderExpiryJob(OrderRepository orders, OrderService service, Clock clock) {
        this.orders = orders;
        this.service = service;
        this.clock = clock;
    }

    /** One transaction per order: a failure in one does not stop the others. */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT10M")
    public void expireOverdue() {
        for (Long id : orders.findOverdueUnpaidIds(clock.instant())) {
            try {
                if (service.expireIfUnpaid(id)) {
                    log.info("Order {} cancelled: payment deadline passed", id);
                }
            } catch (RuntimeException e) {
                log.error("Could not expire unpaid order {}", id, e);
            }
        }
    }
}
