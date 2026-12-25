import { StatsDto } from '../core/models';
import { bucketLabel, defaultRange, hasData, moneyChart, ordersChart, toIsoDate } from './stats-mapping';

const stats: StatsDto = {
  granularity: 'DAY',
  from: '2026-01-01',
  to: '2026-01-31',
  buckets: [
    { period: '2026-01-05', orders: 2, revenue: 100, income: 40 },
    { period: '2026-01-06', orders: 3, revenue: 150.5, income: 60 },
  ],
  totals: { orders: 5, revenue: 250.5, income: 100 },
};

describe('stats mapping', () => {
  it('maps orders to a single series', () => {
    const c = ordersChart(stats);
    expect(c.labels).toEqual(['5 Jan', '6 Jan']);
    expect(c.datasets).toEqual([{ label: 'Orders', data: [2, 3] }]);
  });
  it('maps revenue and income to two series', () => {
    const c = moneyChart(stats);
    expect(c.datasets.map((d) => d.label)).toEqual(['Revenue', 'Income']);
    expect(c.datasets[0].data).toEqual([100, 150.5]);
    expect(c.datasets[1].data).toEqual([40, 60]);
  });
  it('labels buckets per granularity', () => {
    expect(bucketLabel('2026-03-01', 'MONTH')).toBe('Mar 2026');
    expect(bucketLabel('2026-03-02', 'WEEK')).toBe('wk 2 Mar');
  });
  it('detects empty data', () => {
    expect(hasData(null)).toBe(false);
    const zeroFilled = [{ period: '2026-01-05', orders: 0, revenue: 0, income: 0 }];
    expect(hasData({ ...stats, buckets: zeroFilled, totals: { orders: 0, revenue: 0, income: 0 } })).toBe(false);
    expect(hasData(stats)).toBe(true);
  });
  it('default range is 30 days, or 12 months for MONTH', () => {
    const now = new Date(2026, 5, 15);
    expect(toIsoDate(defaultRange('DAY', now).from)).toBe('2026-05-16');
    expect(toIsoDate(defaultRange('MONTH', now).from)).toBe('2025-06-15');
    expect(toIsoDate(defaultRange('WEEK', now).to)).toBe('2026-06-15');
  });
});
