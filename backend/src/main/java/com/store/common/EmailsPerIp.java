package com.store.common;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Limits how many different email addresses one IP address can register or order as a guest with in 24 hours,
 * because each gets emails from the shop. Using an address again does not count.
 */
@Service
public class EmailsPerIp {

    private static final Duration WINDOW = Duration.ofHours(24);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public EmailsPerIp(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Runs in the caller's transaction: a registration or order that fails does not count. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void use(String ip, String email) {
        String network = ClientIp.network(ip);
        // parallel requests from one address are counted one by one, until commit
        jdbc.query("select pg_advisory_xact_lock(4, hashtext(?))", rs -> { }, network);
        Instant now = clock.instant();
        jdbc.update("delete from ip_emails where used_at <= ?", Timestamp.from(now.minus(WINDOW)));
        int known = jdbc.queryForObject("select count(*) from ip_emails where ip = ? and email = ?", Integer.class,
                network, email);
        if (known > 0) {
            return;
        }
        int max = jdbc.queryForObject("select max_emails_per_ip from order_limits where id = 1", Integer.class);
        int used = jdbc.queryForObject("select count(*) from ip_emails where ip = ?", Integer.class, network);
        if (used >= max) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_EMAILS", "At most " + max
                    + " different email addresses can register or order as a guest from your network in 24 hours");
        }
        jdbc.update("insert into ip_emails (ip, email, used_at) values (?, ?, ?)", network, email, Timestamp.from(now));
    }
}
