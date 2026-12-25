package com.store.order;

import java.security.SecureRandom;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Order numbers like {@code ST-2026-7KQ2MX9RTB}. The random part matters: the number and the email are all a guest
 * needs for tracking, so a number must not be guessable from another one.
 */
@Component
public class OrderNumberGenerator {

    /** No 0/O, 1/I/L, so a number can be read out or typed without mistakes. */
    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int LENGTH = 10;

    private final SecureRandom random = new SecureRandom();
    private volatile Supplier<String> fixedSuffix;

    public String next(int year) {
        Supplier<String> fixed = fixedSuffix;
        return "ST-" + year + "-" + (fixed != null ? fixed.get() : randomSuffix());
    }

    /** Only for the dev seeder, whose documented order numbers must stay the same. */
    public void useFixedSuffix(Supplier<String> supplier) {
        this.fixedSuffix = supplier;
    }

    /** Back to random numbers. */
    public void reset() {
        this.fixedSuffix = null;
    }

    private String randomSuffix() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
