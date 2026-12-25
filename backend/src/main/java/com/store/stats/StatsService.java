package com.store.stats;

import com.store.common.BadRequestException;
import com.store.order.OrderStatus;
import com.store.stats.StatsDto.Bucket;
import com.store.stats.StatsDto.Granularity;
import com.store.stats.StatsDto.Totals;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rule 9. Orders with any cancellation status are excluded. Buckets are Postgres date_trunc on created_at
 * converted to UTC (weeks start on Monday). Revenue = sum(total_amount); income = revenue - sum(unit_cost * qty),
 * which is the stored order total_cost snapshot. Empty buckets are filled with zeros.
 */
@Service
@Transactional(readOnly = true)
public class StatsService {

    private static final int DEFAULT_DAYS = 30;
    private static final long MAX_RANGE_DAYS = 3660;

    private final EntityManager em;
    private final Clock clock;

    public StatsService(EntityManager em, Clock clock) {
        this.em = em;
        this.clock = clock;
    }

    public StatsDto stats(Granularity granularity, LocalDate from, LocalDate to) {
        Granularity g = granularity == null ? Granularity.DAY : granularity;
        LocalDate end = to != null ? to : LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS);
        if (start.isAfter(end)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_RANGE_DAYS) {
            throw new BadRequestException("The date range is too large");
        }

        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                        select to_char(date_trunc(:unit, o.created_at at time zone 'UTC'), 'YYYY-MM-DD') as period,
                               count(*) as orders,
                               coalesce(sum(o.total_amount), 0) as revenue,
                               coalesce(sum(o.total_amount - o.total_cost), 0) as income
                        from orders o
                        where o.status not in (:excluded)
                          and o.created_at >= :fromTs and o.created_at < :toTs
                        group by 1 order by 1""")
                .setParameter("unit", g.name().toLowerCase())
                .setParameter("excluded", OrderStatus.CANCELLATION_STATUSES.stream().map(Enum::name).toList())
                .setParameter("fromTs", start.atStartOfDay().toInstant(ZoneOffset.UTC))
                .setParameter("toTs", end.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC))
                .getResultList();

        Map<LocalDate, Bucket> found = new HashMap<>();
        for (Object[] r : rows) {
            LocalDate period = LocalDate.parse((String) r[0]);
            found.put(period, new Bucket(period, ((Number) r[1]).longValue(), money(r[2]), money(r[3])));
        }

        List<Bucket> buckets = new ArrayList<>();
        long orders = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal income = BigDecimal.ZERO;
        for (LocalDate p = first(g, start); !p.isAfter(end); p = next(g, p)) {
            Bucket b = found.getOrDefault(p, new Bucket(p, 0, money(0), money(0)));
            buckets.add(b);
            orders += b.orders();
            revenue = revenue.add(b.revenue());
            income = income.add(b.income());
        }
        return new StatsDto(g, start, end, buckets, new Totals(orders, revenue, income));
    }

    private static LocalDate first(Granularity g, LocalDate d) {
        return switch (g) {
            case DAY -> d;
            case WEEK -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> d.withDayOfMonth(1);
        };
    }

    private static LocalDate next(Granularity g, LocalDate d) {
        return switch (g) {
            case DAY -> d.plusDays(1);
            case WEEK -> d.plusWeeks(1);
            case MONTH -> d.plusMonths(1);
        };
    }

    private static BigDecimal money(Object o) {
        BigDecimal v = o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
        return v.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
