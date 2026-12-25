import { Component, computed, input } from '@angular/core';
import { StockState } from '../core/models';

/** Rule 4: "Only N left" when stock <= threshold, "Out of stock" at 0. Renders nothing for plain in-stock items. */
@Component({
  selector: 'app-stock-badge',
  template: `
    @if (state() !== 'IN_STOCK') {
      <span class="badge" [class.out]="state() === 'OUT'" data-testid="stock-badge" [attr.data-state]="state()">
        {{ text() }}
      </span>
    }
  `,
  styles: `
    .badge { display: inline-block; padding: 2px 10px; border-radius: 12px; font-size: 12px; font-weight: 500;
      background: #fff3cd; color: #7a5b00; }
    .badge.out { background: #f8d7da; color: #842029; }
  `,
})
export class StockBadge {
  readonly stock = input.required<number>();
  readonly stockState = input<StockState>();

  readonly state = computed<StockState>(() => {
    const s = this.stockState();
    if (s) return s;
    return this.stock() <= 0 ? 'OUT' : 'IN_STOCK';
  });
  readonly text = computed(() => (this.state() === 'OUT' ? 'Out of stock' : `Only ${this.stock()} left`));
}
