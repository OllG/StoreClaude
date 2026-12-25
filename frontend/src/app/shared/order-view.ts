import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { statusLabel, shipmentLabel, statusTone } from '../core/labels';
import { OrderDto } from '../core/models';

/** Full order details: status, items, timeline. Reusable by the admin part. */
@Component({
  selector: 'app-order-view',
  imports: [CurrencyPipe, DatePipe],
  template: `
    @let o = order();
    <div data-testid="order-view">
      <h2>Order <span data-testid="order-number">{{ o.orderNumber }}</span></h2>
      <p>
        <span class="chip" [class]="'chip ' + tone(o)" data-testid="order-status" [attr.data-status]="o.status">{{ label(o) }}</span>
        placed {{ o.createdAt | date: 'medium' }}
      </p>
      <p data-testid="order-shipment">
        {{ shipment(o) }}
        @if (o.parcelLockerCode) { – locker {{ o.parcelLockerCode }} }
        @if (o.shippingAddress; as a) { – {{ a.street }}, {{ a.postalCode }} {{ a.city }}, {{ a.country }} }
      </p>
      @if (o.trackingNumber) {
        <p data-testid="order-tracking-number">Tracking number: <b>{{ o.trackingNumber }}</b> @if (o.carrier) { ({{ o.carrier }}) }</p>
      }
      @if (o.returnTrackingNumber) {
        <p data-testid="order-return-tracking">Return tracking number: <b>{{ o.returnTrackingNumber }}</b></p>
      }
      @if (o.cancellationReason) { <p data-testid="order-cancel-reason">Cancellation reason: {{ o.cancellationReason }}</p> }
      @if (o.refundedAt) {
        <p data-testid="order-refund">Refunded {{ o.refundAmount | currency: 'PLN' }} (ref. {{ o.refundReference }})</p>
      }
      <table class="items" data-testid="order-items">
        <thead><tr><th>Product</th><th>Qty</th><th>Unit price</th><th>Total</th></tr></thead>
        <tbody>
          @for (i of o.items; track i.id) {
            <tr data-testid="order-item">
              <td>{{ i.productName }}</td><td>{{ i.quantity }}</td>
              <td>{{ i.unitPrice | currency: 'PLN' }}</td><td>{{ i.lineTotal | currency: 'PLN' }}</td>
            </tr>
          }
        </tbody>
        <tfoot><tr><td colspan="3">Total</td><td data-testid="order-total">{{ o.totalAmount | currency: 'PLN' }}</td></tr></tfoot>
      </table>
      <h3>History</h3>
      <ol class="timeline" data-testid="order-timeline">
        @for (h of o.history; track $index) {
          <li data-testid="order-history-entry">
            <b>{{ statusText(h.status) }}</b> – {{ h.changedAt | date: 'medium' }}
            @if (h.changedBy) { by {{ h.changedBy }} }
            @if (h.note) { <i>({{ h.note }})</i> }
          </li>
        }
      </ol>
    </div>
  `,
  styles: `
    .items { border-collapse: collapse; width: 100%; max-width: 640px; }
    .items th, .items td { text-align: left; padding: 6px 12px 6px 0; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .chip { display: inline-block; padding: 2px 12px; border-radius: 12px; font-size: 13px; background: #cfe2ff; color: #084298; }
    .chip.done { background: #d1e7dd; color: #0f5132; }
    .chip.warn { background: #fff3cd; color: #7a5b00; }
    .chip.bad { background: #f8d7da; color: #842029; }
    .timeline li { margin: 6px 0; }
  `,
})
export class OrderView {
  readonly order = input.required<OrderDto>();
  label = (o: OrderDto) => statusLabel(o.status);
  statusText = statusLabel;
  tone = (o: OrderDto) => statusTone(o.status);
  shipment = (o: OrderDto) => shipmentLabel(o.shipmentMethod);
}
