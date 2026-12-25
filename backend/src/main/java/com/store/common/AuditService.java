package com.store.common;

import java.sql.Timestamp;
import java.time.Clock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who changed what, for changes that have no history of their own (order statuses and restocks do). Runs inside the
 * caller's transaction, so a change and its audit row are saved or rolled back together. Never pass passwords.
 */
@Service
public class AuditService {

    private static final int MAX_DETAILS = 2000;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public AuditService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** actorId null = the system. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long actorId, String action, String targetType, Long targetId, String details) {
        String text = details != null && details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details;
        jdbc.update("insert into audit_log (created_at, actor_id, action, target_type, target_id, details) "
                + "values (?, ?, ?, ?, ?, ?)", Timestamp.from(clock.instant()), actorId, action, targetType, targetId, text);
    }
}
