import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { statusLabel, statusTone } from '../core/labels';
import { OrderDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { OrderView } from '../shared/order-view';

@Component({
  selector: 'app-my-orders',
  imports: [CurrencyPipe, DatePipe, MatButtonModule, OrderView],
  template: `
    <h1>My orders</h1>
    @for (g of groups(); track g.key) {
      <section [attr.data-testid]="'my-orders-' + g.key">
        <h2>{{ g.title }}</h2>
        @for (o of g.orders; track o.id) {
          <div class="row" [attr.data-testid]="'my-order-' + o.orderNumber">
            <span data-testid="my-order-number">{{ o.orderNumber }}</span>
            <span>{{ o.createdAt | date: 'mediumDate' }}</span>
            <span class="chip" [class]="'chip ' + tone(o)" data-testid="my-order-status" [attr.data-status]="o.status">{{ label(o) }}</span>
            <span data-testid="my-order-total">{{ o.totalAmount | currency: 'PLN' }}</span>
            <button mat-button (click)="toggle(o.id)" data-testid="my-order-details">Details</button>
            @if (o.status === 'SHIPPED') {
              <button mat-flat-button (click)="confirm(o)" data-testid="confirm-delivery">Confirm delivery</button>
            }
            @if (open() === o.id) { <div class="details"><app-order-view [order]="o" /></div> }
          </div>
        } @empty { <p data-testid="my-orders-empty">Nothing here.</p> }
      </section>
    }
  `,
  styles: `
    .row { display: flex; gap: 16px; align-items: center; flex-wrap: wrap; padding: 8px 0; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .details { flex-basis: 100%; }
    .chip { padding: 2px 12px; border-radius: 12px; font-size: 13px; background: #cfe2ff; color: #084298; }
    .chip.done { background: #d1e7dd; color: #0f5132; } .chip.warn { background: #fff3cd; color: #7a5b00; } .chip.bad { background: #f8d7da; color: #842029; }
  `,
})
export class MyOrders {
  private readonly api = inject(ShopApi);
  protected readonly orders = signal<OrderDto[]>([]);
  protected readonly open = signal<number | null>(null);
  protected readonly groups = computed(() => [
    { key: 'active', title: 'Active orders', orders: this.orders().filter((o) => o.group !== 'FINISHED') },
    { key: 'finished', title: 'Finished orders', orders: this.orders().filter((o) => o.group === 'FINISHED') },
  ]);
  protected label = (o: OrderDto) => statusLabel(o.status);
  protected tone = (o: OrderDto) => statusTone(o.status);

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.myOrders().subscribe((o) => this.orders.set(o));
  }

  protected toggle(id: number): void {
    this.open.update((c) => (c === id ? null : id));
  }

  protected confirm(o: OrderDto): void {
    this.api.confirmDelivery(o.id).subscribe(() => this.load());
  }
}
