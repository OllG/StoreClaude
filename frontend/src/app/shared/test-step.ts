import { Component, computed, inject, input, output } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { catchError, map, of } from 'rxjs';
import { OrderStatus } from '../core/models';
import { ShopApi } from '../core/shop-api.service';

const NEXT: Partial<Record<OrderStatus, string>> = {
  AWAITING_PAYMENT: 'Paid',
  IN_REALIZATION: 'Shipped',
  AWAITING_COURIER: 'Shipped',
  SHIPPED: 'Received',
  RETURN_CREATED: 'Return shipped',
  RETURN_IN_TRANSIT: 'Return received',
  RETURN_RECEIVED: 'Refund sent',
  CANCELLED_AWAITING_REFUND: 'Refund sent',
};

/** TESTING ONLY: a button that moves the order to its next step. Shown only when the server allows it. */
@Component({
  selector: 'app-test-step',
  imports: [MatButtonModule],
  template: `
    @if (enabled() && next(); as step) {
      <span class="test">
        <b>TESTING</b>
        <button mat-stroked-button type="button" (click)="advance.emit()" data-testid="test-advance">Next step: {{ step }}</button>
      </span>
    }
  `,
  styles: `.test { display: inline-flex; gap: 0.5rem; align-items: center; border: 2px dashed #b26a00; border-radius: 0.5rem; padding: 0.25rem 0.5rem; margin: 0.25rem 0; color: #b26a00; }`,
})
export class TestStep {
  readonly status = input.required<OrderStatus>();
  readonly advance = output<void>();
  protected readonly enabled = toSignal(
    inject(ShopApi)
      .testing.pipe(
        map((t) => t.orderSteps),
        catchError(() => of(false)),
      ),
    { initialValue: false },
  );
  protected readonly next = computed(() => NEXT[this.status()]);
}
