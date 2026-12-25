import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RETURN_QUESTION, canBuyerCancel, canBuyerReturn, cancelQuestion, statusLabel, statusTone } from '../core/labels';
import { OrderDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { OrderView } from '../shared/order-view';
import { TestStep } from '../shared/test-step';

@Component({
  selector: 'app-my-orders',
  imports: [CurrencyPipe, DatePipe, MatButtonModule, OrderView, TestStep],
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
            @if (returnable(o)) {
              <button mat-button (click)="sendBack(o)" data-testid="return-order">Return order</button>
            }
            @if (cancellable(o)) {
              <button mat-button (click)="cancel(o)" data-testid="cancel-order">Cancel order</button>
            }
            <app-test-step [status]="o.status" (advance)="testAdvance(o)" />
            @if (open() === o.id) { <div class="details"><app-order-view [order]="o" /></div> }
          </div>
        } @empty { <p data-testid="my-orders-empty">Nothing here.</p> }
      </section>
    }
  `,
  styles: `
    .row { display: flex; gap: 1rem; align-items: center; flex-wrap: wrap; padding: 0.5rem 0; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .details { flex-basis: 100%; }
    .chip { padding: 0.125rem 0.75rem; border-radius: 0.75rem; font-size: 0.8125rem; background: #cfe2ff; color: #084298; }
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
  protected readonly cancellable = canBuyerCancel;
  protected readonly returnable = canBuyerReturn;

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.myOrders().subscribe((o) => this.orders.set(o));
  }

  protected toggle(id: number): void {
    this.open.update((c) => (c === id ? null : id));
  }

  protected cancel(o: OrderDto): void {
    if (!window.confirm(cancelQuestion(o.status))) return;
    // reload also after an error: the order may have changed in the meantime
    this.api.cancelMyOrder(o.id).subscribe({ next: () => this.load(), error: () => this.load() });
  }

  protected sendBack(o: OrderDto): void {
    if (!window.confirm(RETURN_QUESTION)) return;
    this.api.returnMyOrder(o.id).subscribe({
      next: () => {
        this.load();
        this.open.set(o.id); // show the return tracking number
      },
      error: () => this.load(),
    });
  }

  protected testAdvance(o: OrderDto): void {
    this.api.testAdvanceMyOrder(o.id).subscribe({ next: () => this.load(), error: () => this.load() });
  }

  protected confirm(o: OrderDto): void {
    this.api.confirmDelivery(o.id).subscribe(() => this.load());
  }
}
