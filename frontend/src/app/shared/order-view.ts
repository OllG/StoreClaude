import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { PAYMENT_METHOD_LABELS, statusLabel, shipmentLabel, statusTone } from '../core/labels';
import { OrderDto, TrackingDto } from '../core/models';

/** A full order, or the public tracking view that lacks the personal fields. */
type ViewedOrder = TrackingDto & Partial<Pick<OrderDto, 'shippingAddress' | 'parcelLockerCode' | 'refundReference'>>;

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
      <p data-testid="order-payment">
        Payment: {{ payment[o.paymentMethod] }}
        @if (o.status === 'AWAITING_PAYMENT' && o.paymentDueAt) { – please pay by <b>{{ o.paymentDueAt | date: 'medium' }}</b> }
      </p>
      @if (o.trackingNumber) {
        <p data-testid="order-tracking-number">Tracking number: <b>{{ o.trackingNumber }}</b> @if (o.carrier) { ({{ o.carrier }}) }</p>
      }
      @if (o.returnTrackingNumber) {
        <p data-testid="order-return-tracking">Return tracking number: <b>{{ o.returnTrackingNumber }}</b></p>
      }
      @if (o.cancellationReason) { <p data-testid="order-cancel-reason">Cancellation reason: {{ o.cancellationReason }}</p> }
      @if (o.refundedAt) {
        <p data-testid="order-refund">Refunded {{ o.refundAmount | currency: 'PLN' }} @if (o.refundReference) { (ref. {{ o.refundReference }}) }</p>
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
    .items { border-collapse: collapse; width: 100%; max-width: 40rem; }
    .items th, .items td { text-align: left; padding: 0.375rem 0.75rem 0.375rem 0; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .chip { display: inline-block; padding: 0.125rem 0.75rem; border-radius: 0.75rem; font-size: 0.8125rem; background: #cfe2ff; color: #084298; }
    .chip.done { background: #d1e7dd; color: #0f5132; }
    .chip.warn { background: #fff3cd; color: #7a5b00; }
    .chip.bad { background: #f8d7da; color: #842029; }
    .timeline li { margin: 0.375rem 0; }
  `,
})
export class OrderView {
  readonly order = input.required<ViewedOrder>();
  label = (o: ViewedOrder) => statusLabel(o.status);
  statusText = statusLabel;
  payment = PAYMENT_METHOD_LABELS;
  tone = (o: ViewedOrder) => statusTone(o.status);
  shipment = (o: ViewedOrder) => shipmentLabel(o.shipmentMethod);
}
