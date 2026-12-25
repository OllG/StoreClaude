package com.store.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One-time links sent by email: at most one per account and purpose, stored only as a hash. */
@Service
@Transactional
public class EmailTokens {

    public enum Purpose {
        CONFIRM_EMAIL(Duration.ofHours(24)), RESET_PASSWORD(Duration.ofHours(1));

        private final Duration lifetime;

        Purpose(Duration lifetime) {
            this.lifetime = lifetime;
        }
    }

    /** No second email of one kind to an account within this time, so nobody can flood a mailbox. */
    private static final Duration COOLDOWN = Duration.ofMinutes(2);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public EmailTokens(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** A new token that replaces the previous one of the same kind, keeping its deadline if that was still valid. */
    public String issue(long userId, Purpose purpose) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        jdbc.update("insert into email_tokens (user_id, purpose, token_hash, created_at, expires_at) "
                        + "values (?, ?, ?, ?, ?) on conflict (user_id, purpose) do update set "
                        + "token_hash = excluded.token_hash, created_at = excluded.created_at, expires_at = case "
                        + "when email_tokens.expires_at > excluded.created_at then email_tokens.expires_at "
                        + "else excluded.expires_at end",
                userId, purpose.name(), hash(token), Timestamp.from(now), Timestamp.from(now.plus(purpose.lifetime)));
        return token;
    }

    public boolean recentlyIssued(long userId, Purpose purpose) {
        return exists("created_at > ?", userId, purpose, clock.instant().minus(COOLDOWN));
    }

    public boolean stillValid(long userId, Purpose purpose) {
        return exists("expires_at > ?", userId, purpose, clock.instant());
    }

    /** The owner of a valid token, which is used up. A rollback of the caller's transaction keeps it. */
    public Optional<Long> consume(String token, Purpose purpose) {
        return jdbc.queryForList("delete from email_tokens where token_hash = ? and purpose = ? and expires_at > ? "
                        + "returning user_id", Long.class, hash(token), purpose.name(), Timestamp.from(clock.instant()))
                .stream().findFirst();
    }

    public void revokeAll(long userId) {
        jdbc.update("delete from email_tokens where user_id = ?", userId);
    }

    private boolean exists(String condition, long userId, Purpose purpose, Instant than) {
        return jdbc.queryForObject("select count(*) from email_tokens where user_id = ? and purpose = ? and " + condition,
                Integer.class, userId, purpose.name(), Timestamp.from(than)) > 0;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
