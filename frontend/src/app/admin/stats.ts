import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Chart, ChartConfiguration } from 'chart.js';
import { BaseChartDirective } from 'ng2-charts';
import { AdminApi } from '../core/admin-api.service';
import { Granularity, StatsDto } from '../core/models';
import { defaultRange, hasData, moneyChart, ordersChart, toIsoDate } from './stats-mapping';

const COLORS = { orders: '#2563eb', revenue: '#2563eb', income: '#d97706' };
const pln = new Intl.NumberFormat('pl-PL', { style: 'currency', currency: 'PLN' });
const grid = { color: 'rgba(0,0,0,0.08)' };

@Component({
  selector: 'app-stats',
  imports: [CurrencyPipe, FormsModule, MatButtonToggleModule, MatDatepickerModule, MatFormFieldModule, MatInputModule, BaseChartDirective],
  providers: [provideNativeDateAdapter()],
  template: `
    <h1>Stats</h1>
    <div class="adm-toolbar">
      <mat-button-toggle-group [value]="granularity()" (change)="setGranularity($event.value)" aria-label="Granularity" data-testid="stats-granularity">
        <mat-button-toggle value="DAY" data-testid="stats-granularity-DAY">Day</mat-button-toggle>
        <mat-button-toggle value="WEEK" data-testid="stats-granularity-WEEK">Week</mat-button-toggle>
        <mat-button-toggle value="MONTH" data-testid="stats-granularity-MONTH">Month</mat-button-toggle>
      </mat-button-toggle-group>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>From</mat-label>
        <input matInput [matDatepicker]="fromPicker" [ngModel]="from()" (ngModelChange)="from.set($event); load()" data-testid="stats-from" />
        <mat-datepicker-toggle matIconSuffix [for]="fromPicker" />
        <mat-datepicker #fromPicker />
      </mat-form-field>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>To</mat-label>
        <input matInput [matDatepicker]="toPicker" [ngModel]="to()" (ngModelChange)="to.set($event); load()" data-testid="stats-to" />
        <mat-datepicker-toggle matIconSuffix [for]="toPicker" />
        <mat-datepicker #toPicker />
      </mat-form-field>
    </div>
    @if (stats(); as s) {
      <div class="tiles">
        <div class="tile" data-testid="stats-tile-orders"><span class="adm-muted">Orders</span><b data-testid="stats-orders">{{ s.totals.orders }}</b></div>
        <div class="tile" data-testid="stats-tile-revenue"><span class="adm-muted">Revenue</span><b data-testid="stats-revenue">{{ s.totals.revenue | currency: 'PLN' }}</b></div>
        <div class="tile" data-testid="stats-tile-income"><span class="adm-muted">Income</span><b data-testid="stats-income">{{ s.totals.income | currency: 'PLN' }}</b></div>
      </div>
      @if (hasData()) {
        <h3>Orders per {{ unit() }}</h3>
        <div class="chart" data-testid="chart-orders"><canvas baseChart type="bar" [data]="ordersData()" [options]="ordersOptions" aria-label="Orders per period"></canvas></div>
        <h3>Revenue and income per {{ unit() }}</h3>
        <div class="chart" data-testid="chart-money"><canvas baseChart type="line" [data]="moneyData()" [options]="moneyOptions" aria-label="Revenue and income per period"></canvas></div>
      } @else {
        <p class="adm-muted" data-testid="stats-empty">No orders in this period.</p>
      }
    }
  `,
  styles: `
    .tiles { display: flex; gap: 1rem; flex-wrap: wrap; margin: 0.75rem 0; }
    .tile { border: 1px solid var(--mat-sys-outline-variant); border-radius: 0.5rem; padding: 0.75rem 1.25rem; display: flex; flex-direction: column; min-width: 10rem; }
    .tile b { font-size: 1.5rem; }
    @media (max-width: 600px) { .tiles { gap: 8px; } .tile { flex: 1 1 100%; box-sizing: border-box; } }
    .chart { position: relative; height: 18.75rem; max-width: 60rem; }
  `,
})
export class Stats {
  private readonly api = inject(AdminApi);
  protected readonly granularity = signal<Granularity>('DAY');
  protected readonly from = signal<Date>(defaultRange('DAY').from);
  protected readonly to = signal<Date>(defaultRange('DAY').to);
  protected readonly stats = signal<StatsDto | null>(null);
  protected readonly hasData = computed(() => hasData(this.stats()));
  protected readonly unit = computed(() => this.granularity().toLowerCase());
  protected readonly ordersData = computed<ChartConfiguration<'bar'>['data']>(() => {
    const c = ordersChart(this.stats()!);
    return { labels: c.labels, datasets: c.datasets.map((d) => ({ ...d, backgroundColor: COLORS.orders, borderRadius: 3 })) };
  });
  protected readonly moneyData = computed<ChartConfiguration<'line'>['data']>(() => {
    const c = moneyChart(this.stats()!);
    const colors = [COLORS.revenue, COLORS.income];
    return {
      labels: c.labels,
      datasets: c.datasets.map((d, i) => ({ ...d, borderColor: colors[i], backgroundColor: colors[i], pointRadius: 2, tension: 0.2 })),
    };
  });
  protected readonly ordersOptions: ChartConfiguration<'bar'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: { legend: { display: false } },
    scales: { x: { grid: { display: false } }, y: { beginAtZero: true, ticks: { precision: 0 }, grid, title: { display: true, text: 'Orders' } } },
  };
  protected readonly moneyOptions: ChartConfiguration<'line'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    interaction: { mode: 'index', intersect: false },
    plugins: {
      legend: { display: true, position: 'top' },
      tooltip: { callbacks: { label: (c) => `${c.dataset.label}: ${pln.format(Number(c.parsed.y))}` } },
    },
    scales: {
      x: { grid: { display: false } },
      y: { beginAtZero: true, grid, ticks: { callback: (v) => pln.format(Number(v)) } },
    },
  };

  constructor() {
    // chart text is drawn in px, so it follows the page's text size here
    Chart.defaults.font.size = 0.75 * (parseFloat(getComputedStyle(document.documentElement).fontSize) || 16);
    this.load();
  }

  protected setGranularity(g: Granularity) {
    this.granularity.set(g);
    const r = defaultRange(g);
    this.from.set(r.from);
    this.to.set(r.to);
    this.load();
  }

  protected load() {
    const f = this.from();
    const t = this.to();
    if (!f || !t) return;
    this.api.stats(this.granularity(), toIsoDate(f), toIsoDate(t)).subscribe((s) => this.stats.set(s));
  }
}
