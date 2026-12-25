package com.store.stats;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StatsDto(Granularity granularity, LocalDate from, LocalDate to, List<Bucket> buckets, Totals totals) {

    public enum Granularity { DAY, WEEK, MONTH }

    /** period = first day of the bucket (day, Monday of the week, or first of the month), in UTC. */
    public record Bucket(LocalDate period, long orders, BigDecimal revenue, BigDecimal income) {
    }

    public record Totals(long orders, BigDecimal revenue, BigDecimal income) {
    }
}
