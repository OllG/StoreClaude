package com.store.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /** Inject this wherever time is read, so tests and the seeder can control it. */
    @Bean
    SettableClock clock() {
        return new SettableClock();
    }
}
