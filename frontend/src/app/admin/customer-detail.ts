import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../core/admin-api.service';
import { ORDER_STATUS_LABELS, shipmentLabel } from '../core/labels';
import { AddressDto, AddressRequest, OrderSummaryDto, UserDto } from '../core/models';
import { apiError } from '../shared/util';

const EMPTY: AddressRequest = { label: '', street: '', city: '', postalCode: '', country: 'Poland', isDefault: false };

@Component({
  selector: 'app-customer-detail',
  imports: [CurrencyPipe, DatePipe, FormsModule, RouterLink, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule],
  template: `
    <a mat-button routerLink="/admin/customers" data-testid="customer-back">&larr; Customers</a>
    @if (user(); as u) {
      <h1 data-testid="customer-name">{{ u.firstName }} {{ u.lastName }}</h1>
      @if (u.preferredShipmentMethod) {
        <p class="adm-muted" data-testid="customer-preference">
          Preferred shipment: {{ shipment(u.preferredShipmentMethod) }}
          @if (u.lastParcelLockerCode) { (locker {{ u.lastParcelLockerCode }}) }
        </p>
      }
      <section class="adm-panel">
        <h3>Contact</h3>
        <div class="adm-row" data-testid="customer-contact-form">
          <mat-form-field subscriptSizing="dynamic"><mat-label>Email</mat-label><input matInput [(ngModel)]="email" data-testid="customer-email" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>Phone</mat-label><input matInput [(ngModel)]="phone" data-testid="customer-phone" /></mat-form-field>
          <button mat-flat-button (click)="saveContact()" data-testid="customer-contact-save">Save</button>
        </div>
        @if (contactError()) { <p class="adm-error" role="alert" data-testid="customer-contact-error">{{ contactError() }}</p> }
        @if (contactOk()) { <p data-testid="customer-contact-ok">Saved.</p> }
      </section>

      <section class="adm-panel">
        <h3>Addresses</h3>
        @if (addresses().length === 0) { <p class="adm-muted" data-testid="customer-address-empty">No saved addresses.</p> }
        <ul data-testid="customer-address-list">
          @for (a of addresses(); track a.id) {
            <li [attr.data-testid]="'customer-address-' + a.id">
              <b data-testid="customer-address-label">{{ a.label }}</b>
              <span data-testid="customer-address-text">{{ a.street }}, {{ a.postalCode }} {{ a.city }}, {{ a.country }}</span>
              @if (a.isDefault) { <span class="adm-chip" data-testid="customer-address-default">Default</span> }
              <button mat-button (click)="edit(a)" data-testid="customer-address-edit">Edit</button>
              <button mat-button color="warn" (click)="remove(a)" data-testid="customer-address-delete">Delete</button>
            </li>
          }
        </ul>
        <div class="adm-row" data-testid="customer-address-form">
          <mat-form-field subscriptSizing="dynamic"><mat-label>Label</mat-label><input matInput [(ngModel)]="form.label" data-testid="customer-address-input-label" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>Street</mat-label><input matInput [(ngModel)]="form.street" data-testid="customer-address-input-street" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>Postal code</mat-label><input matInput [(ngModel)]="form.postalCode" data-testid="customer-address-input-postal-code" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>City</mat-label><input matInput [(ngModel)]="form.city" data-testid="customer-address-input-city" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>Country</mat-label><input matInput [(ngModel)]="form.country" data-testid="customer-address-input-country" /></mat-form-field>
          <mat-checkbox [(ngModel)]="form.isDefault" data-testid="customer-address-input-default">Default</mat-checkbox>
          <button mat-flat-button [disabled]="!formValid()" (click)="saveAddress()" data-testid="customer-address-save">{{ editingId ? 'Update' : 'Add' }} address</button>
          @if (editingId) { <button mat-button (click)="resetForm()" data-testid="customer-address-cancel-edit">Cancel</button> }
        </div>
      </section>

      <section class="adm-panel">
        <h3>Orders</h3>
        @if (orders().length === 0) { <p class="adm-muted" data-testid="customer-orders-empty">No orders.</p> }
        <table class="adm-table" data-testid="customer-orders">
          <tbody>
            @for (o of orders(); track o.id) {
              <tr [attr.data-testid]="'customer-order-' + o.orderNumber">
                <td>{{ o.orderNumber }}</td><td data-label="Date">{{ o.createdAt | date: 'short' }}</td>
                <td data-label="Status" data-testid="customer-order-status" [attr.data-status]="o.status">{{ statusText(o) }}</td>
                <td data-label="Total">{{ o.totalAmount | currency: 'PLN' }}</td>
                <td><a mat-button [routerLink]="['/admin/orders', o.id]" data-testid="customer-order-open">Open</a></td>
              </tr>
            }
          </tbody>
        </table>
      </section>
    }
  `,
})
export class CustomerDetail implements OnInit {
  private readonly api = inject(AdminApi);
  readonly id = input.required<string>();
  protected readonly user = signal<UserDto | null>(null);
  protected readonly addresses = signal<AddressDto[]>([]);
  protected readonly orders = signal<OrderSummaryDto[]>([]);
  protected readonly contactError = signal<string | null>(null);
  protected readonly contactOk = signal(false);
  protected email = '';
  protected phone = '';
  protected form: AddressRequest = { ...EMPTY };
  protected editingId: number | null = null;
  protected shipment = shipmentLabel;
  protected statusText = (o: OrderSummaryDto) => ORDER_STATUS_LABELS[o.status];

  ngOnInit() {
    this.api.user(+this.id()).subscribe((d) => {
      this.setUser(d.user);
      this.addresses.set(d.addresses);
      this.orders.set(d.orders);
    });
  }
  private setUser(u: UserDto) {
    this.user.set(u);
    this.email = u.email;
    this.phone = u.phone;
  }
  protected saveContact() {
    this.contactError.set(null);
    this.contactOk.set(false);
    this.api.updateUserContact(+this.id(), { email: this.email.trim(), phone: this.phone.trim() }).subscribe({
      next: (u) => {
        this.setUser(u);
        this.contactOk.set(true);
      },
      error: (e) => this.contactError.set(apiError(e).message),
    });
  }
  protected formValid() {
    const f = this.form;
    return !!(f.label.trim() && f.street.trim() && f.city.trim() && f.postalCode.trim() && f.country.trim());
  }
  protected edit(a: AddressDto) {
    this.editingId = a.id;
    const { id: _id, ...rest } = a;
    this.form = { ...rest };
  }
  protected resetForm() {
    this.editingId = null;
    this.form = { ...EMPTY };
  }
  private reloadAddresses() {
    this.api.userAddresses(+this.id()).subscribe((a) => this.addresses.set(a));
  }
  protected saveAddress() {
    const uid = +this.id();
    const req = this.editingId
      ? this.api.updateUserAddress(uid, this.editingId, this.form)
      : this.api.addUserAddress(uid, this.form);
    req.subscribe(() => {
      this.resetForm();
      this.reloadAddresses();
    });
  }
  protected remove(a: AddressDto) {
    this.api.deleteUserAddress(+this.id(), a.id).subscribe(() => this.reloadAddresses());
  }
}
