import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { filter } from 'rxjs';
import { AdminApi } from '../core/admin-api.service';
import { OrderDto } from '../core/models';
import { OrderView } from '../shared/order-view';
import { orderActions } from './order-actions';
import { CancelDialog, EditContactDialog, ReceiveDialog, RefundDialog } from './order-dialogs';

@Component({
  selector: 'app-order-detail',
  imports: [DatePipe, FormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, OrderView],
  template: `
    <a mat-button routerLink="/admin/orders" data-testid="order-back">&larr; Orders</a>
    @if (order(); as o) {
      <div data-testid="admin-order-detail" [attr.data-status]="o.status">
        <app-order-view [order]="o" />
        <p data-testid="order-contact">
          Contact: {{ o.contact.firstName }} {{ o.contact.lastName }}, {{ o.contact.email }}, {{ o.contact.phone }}
          @if (o.userId) { (<a [routerLink]="['/admin/customers', o.userId]" data-testid="order-customer-link">customer</a>) } @else { (guest) }
        </p>
        @if (o.paidAt) { <p data-testid="order-paid">Paid {{ o.paidAt | date: 'medium' }}</p> }
        @if (o.returnReceivedAt) { <p data-testid="order-return-received">Return received {{ o.returnReceivedAt | date: 'medium' }}</p> }

        <section class="adm-panel" data-testid="order-actions">
          <h3>Actions</h3>
          @let a = actions();
          <div class="adm-row">
            @if (a.markPaid) { <button mat-flat-button (click)="markPaid()" data-testid="action-mark-paid">Mark paid</button> }
            @if (a.toAwaitingCourier) { <button mat-flat-button (click)="setStatus('AWAITING_COURIER')" data-testid="action-awaiting-courier">Move to "Awaiting courier"</button> }
            @if (a.markShipped) {
              <button mat-flat-button [disabled]="!a.markShippedEnabled" (click)="setStatus('SHIPPED')" data-testid="action-mark-shipped">Mark shipped</button>
              @if (!a.markShippedEnabled) { <span class="adm-muted" data-testid="shipped-hint">Save a tracking number first.</span> }
            }
            @if (a.markDelivered) { <button mat-flat-button (click)="setStatus('DELIVERED')" data-testid="action-mark-delivered">Mark delivered</button> }
            @if (a.markReturnShipped) { <button mat-flat-button (click)="setStatus('RETURN_IN_TRANSIT')" data-testid="action-return-shipped">Mark return shipped</button> }
            @if (a.receive) { <button mat-flat-button (click)="receive()" data-testid="action-receive">Received &amp; inspected</button> }
            @if (a.refund) { <button mat-flat-button (click)="refund()" data-testid="action-refund">Refund sent</button> }
            @if (a.editContact) { <button mat-stroked-button (click)="editContact()" data-testid="action-edit-contact">Edit contact / address</button> }
            @if (a.cancel) { <button mat-stroked-button color="warn" (click)="cancel()" data-testid="action-cancel">Cancel order</button> }
          </div>
          @if (a.receiveWarning) {
            <p class="adm-error" data-testid="return-warning">No return tracking number is recorded yet. You can still receive the parcel.</p>
          }
          @if (a.shipmentForm) {
            <div class="adm-row" data-testid="shipment-form">
              <mat-form-field subscriptSizing="dynamic"><mat-label>Carrier</mat-label><input matInput [(ngModel)]="carrier" data-testid="shipment-carrier" /></mat-form-field>
              <mat-form-field subscriptSizing="dynamic"><mat-label>Tracking number</mat-label><input matInput [(ngModel)]="tracking" data-testid="shipment-tracking" /></mat-form-field>
              <button mat-stroked-button [disabled]="!carrier.trim() || !tracking.trim()" (click)="saveShipment()" data-testid="shipment-save">Save shipment</button>
            </div>
          }
          @if (a.returnTrackingForm) {
            <div class="adm-row" data-testid="return-form">
              <mat-form-field subscriptSizing="dynamic"><mat-label>Return tracking number</mat-label><input matInput [(ngModel)]="returnTracking" data-testid="return-tracking" /></mat-form-field>
              <button mat-stroked-button [disabled]="!returnTracking.trim()" (click)="saveReturn()" data-testid="return-save">Save return tracking</button>
            </div>
          }
          @if (!anyAction()) { <p class="adm-muted" data-testid="no-actions">No actions available for this status.</p> }
        </section>
      </div>
    }
  `,
})
export class OrderDetail implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly dialog = inject(MatDialog);
  readonly id = input.required<string>();
  protected readonly order = signal<OrderDto | null>(null);
  protected readonly actions = computed(() => orderActions(this.order() ?? { status: 'DELIVERED', trackingNumber: null, returnTrackingNumber: null }));
  protected readonly anyAction = computed(() => {
    const a = this.actions();
    return a.markPaid || a.toAwaitingCourier || a.shipmentForm || a.markDelivered || a.cancel || a.markReturnShipped || a.returnTrackingForm || a.receive || a.refund || a.editContact;
  });
  protected carrier = '';
  protected tracking = '';
  protected returnTracking = '';

  ngOnInit() {
    this.api.order(+this.id()).subscribe((o) => this.set(o));
  }
  private set(o: OrderDto) {
    this.order.set(o);
    this.carrier = o.carrier ?? '';
    this.tracking = o.trackingNumber ?? '';
    this.returnTracking = o.returnTrackingNumber ?? '';
  }
  private get oid() {
    return this.order()!.id;
  }
  protected markPaid() {
    this.api.markPaid(this.oid).subscribe((o) => this.set(o));
  }
  protected setStatus(s: 'AWAITING_COURIER' | 'SHIPPED' | 'DELIVERED' | 'RETURN_IN_TRANSIT') {
    this.api.setStatus(this.oid, s).subscribe((o) => this.set(o));
  }
  protected saveShipment() {
    this.api.setShipment(this.oid, this.carrier.trim(), this.tracking.trim()).subscribe((o) => this.set(o));
  }
  protected saveReturn() {
    this.api.setReturnShipment(this.oid, this.returnTracking.trim()).subscribe((o) => this.set(o));
  }
  protected cancel() {
    const o = this.order()!;
    const path = this.actions().cancelPath!;
    this.dialog
      .open(CancelDialog, { data: { order: o, path } })
      .afterClosed()
      .pipe(filter((r): r is string => !!r))
      .subscribe((reason) => this.api.cancel(o.id, reason).subscribe((n) => this.set(n)));
  }
  protected receive() {
    const o = this.order()!;
    this.dialog
      .open(ReceiveDialog, { data: { order: o, warning: this.actions().receiveWarning } })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe((r) => this.api.returnReceived(o.id, r.items, r.note).subscribe((n) => this.set(n)));
  }
  protected refund() {
    const o = this.order()!;
    this.dialog
      .open(RefundDialog, { data: { order: o } })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe((r) => this.api.refund(o.id, r.reference, r.amount).subscribe((n) => this.set(n)));
  }
  protected editContact() {
    const o = this.order()!;
    this.dialog
      .open(EditContactDialog, { data: { order: o } })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe((r) => this.api.setOrderContact(o.id, r).subscribe((n) => this.set(n)));
  }
}
