package com.store.auth;

import com.store.common.ApiException;
import com.store.common.ClientIp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Slows down password guessing. Two counters per attempt:
 * <ul>
 * <li>email + IP: a growing wait after 5 failures (1, 2, 4, 8, then 15 minutes);</li>
 * <li>email from any IP: a short fixed wait after every 30 failures, for attacks from many addresses. It is
 * deliberately mild, because anyone can trigger it to annoy the account's owner.</li>
 * </ul>
 * Unknown emails are counted too, so the answer does not reveal whether an account exists. Kept in memory: enough
 * for a single backend instance, and a restart clears it.
 */
@Component
public class LoginThrottle {

    private static final int PAIR_LIMIT = 5;
    private static final int EMAIL_LIMIT = 30;
    private static final Duration PAIR_WAIT = Duration.ofMinutes(1);
    private static final Duration PAIR_MAX_WAIT = Duration.ofMinutes(15);
    private static final Duration EMAIL_WAIT = Duration.ofMinutes(5);
    private static final Duration FORGET_AFTER = Duration.ofHours(1);
    private static final int MAX_ENTRIES = 50_000;

    private record Attempts(int failures, Instant last, Instant blockedUntil) {
    }

    private final Clock clock;
    /** Least recently used entries are dropped first, so random emails cannot fill the memory. */
    private final Map<String, Attempts> entries = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Attempts> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Throws 429 while the email is blocked. Call it before checking the password. */
    public synchronized void check(String email, String ip) {
        Instant now = clock.instant();
        if (blocked(pairKey(email, ip), now) || blocked(emailKey(email), now)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many failed attempts. Please wait a few minutes and try again");
        }
    }

    public synchronized void failed(String email, String ip) {
        Instant now = clock.instant();
        Attempts pair = next(pairKey(email, ip), now);
        Instant pairUntil = null;
        if (pair.failures() >= PAIR_LIMIT) {
            int doublings = Math.min(pair.failures() - PAIR_LIMIT, 4);
            Duration wait = PAIR_WAIT.multipliedBy(1L << doublings);
            pairUntil = now.plus(wait.compareTo(PAIR_MAX_WAIT) > 0 ? PAIR_MAX_WAIT : wait);
        }
        entries.put(pairKey(email, ip), new Attempts(pair.failures(), now, pairUntil));

        Attempts any = next(emailKey(email), now);
        boolean limit = any.failures() >= EMAIL_LIMIT;
        // Attempts that passed check() before the block started must not lift it when they fail.
        Instant current = blocked(emailKey(email), now) ? entries.get(emailKey(email)).blockedUntil() : null;
        entries.put(emailKey(email),
                new Attempts(limit ? 0 : any.failures(), now, limit ? now.plus(EMAIL_WAIT) : current));
    }

    /** Clears only this address's counter: the owner logging in must not reset an ongoing attack from elsewhere. */
    public synchronized void succeeded(String email, String ip) {
        entries.remove(pairKey(email, ip));
    }

    private boolean blocked(String key, Instant now) {
        Attempts e = entries.get(key);
        return e != null && e.blockedUntil() != null && e.blockedUntil().isAfter(now);
    }

    private Attempts next(String key, Instant now) {
        Attempts e = entries.get(key);
        boolean fresh = e == null || e.last().plus(FORGET_AFTER).isBefore(now);
        return new Attempts(fresh ? 1 : e.failures() + 1, now, null);
    }

    private static String pairKey(String email, String ip) {
        return "p|" + ClientIp.network(ip) + "|" + email;
    }

    private static String emailKey(String email) {
        return "e|" + email;
    }
}
