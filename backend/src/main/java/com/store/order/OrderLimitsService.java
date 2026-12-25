package com.store.order;

import com.store.common.AuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The single row of {@code order_limits}. */
@Service
@Transactional
public class OrderLimitsService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public OrderLimitsService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public OrderLimits get() {
        return jdbc.queryForObject("select max_unpaid_per_email, max_unpaid_per_user, max_unpaid_per_ip, "
                + "max_reserved_pieces_per_ip, max_reserved_pieces_per_user, max_emails_per_ip from order_limits where id = 1", (r, n) -> new OrderLimits(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getInt(5), r.getInt(6)));
    }

    public OrderLimits update(long actorId, OrderLimits limits) {
        OrderLimits before = get();
        jdbc.update("update order_limits set max_unpaid_per_email = ?, max_unpaid_per_user = ?, "
                        + "max_unpaid_per_ip = ?, max_reserved_pieces_per_ip = ?, max_reserved_pieces_per_user = ?, max_emails_per_ip = ? where id = 1",
                limits.maxUnpaidPerEmail(), limits.maxUnpaidPerUser(), limits.maxUnpaidPerIp(),
                limits.maxReservedPiecesPerIp(), limits.maxReservedPiecesPerUser(), limits.maxEmailsPerIp());
        audit.record(actorId, "ORDER_LIMITS_CHANGED", "SETTINGS", 1L, before + " -> " + limits);
        return limits;
    }
}
