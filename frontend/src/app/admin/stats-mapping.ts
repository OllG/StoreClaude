import { Granularity, StatsDto } from '../core/models';

export interface ChartSeries {
  labels: string[];
  datasets: { label: string; data: number[] }[];
}

/** Label of a bucket start date for the axis. */
export function bucketLabel(period: string, g: Granularity): string {
  const [y, m, d] = period.slice(0, 10).split('-').map(Number);
  if (!y || !m || !d) return period;
  const mon = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'][m - 1];
  if (g === 'MONTH') return `${mon} ${y}`;
  if (g === 'WEEK') return `wk ${d} ${mon}`;
  return `${d} ${mon}`;
}

export function ordersChart(s: StatsDto): ChartSeries {
  return {
    labels: s.buckets.map((b) => bucketLabel(b.period, s.granularity)),
    datasets: [{ label: 'Orders', data: s.buckets.map((b) => b.orders) }],
  };
}

export function moneyChart(s: StatsDto): ChartSeries {
  return {
    labels: s.buckets.map((b) => bucketLabel(b.period, s.granularity)),
    datasets: [
      { label: 'Revenue', data: s.buckets.map((b) => b.revenue) },
      { label: 'Income', data: s.buckets.map((b) => b.income) },
    ],
  };
}

export const hasData = (s: StatsDto | null): boolean => !!s && s.totals.orders > 0;

export function toIsoDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** Default range: last 30 days; for MONTH the last 12 months. */
export function defaultRange(g: Granularity, now = new Date()): { from: Date; to: Date } {
  const from = new Date(now);
  if (g === 'MONTH') from.setMonth(from.getMonth() - 12);
  else from.setDate(from.getDate() - 30);
  return { from, to: new Date(now) };
}
