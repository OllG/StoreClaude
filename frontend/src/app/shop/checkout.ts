import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatRadioModule } from '@angular/material/radio';
import { MatSelectModule } from '@angular/material/select';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { CartSyncService } from '../core/cart-sync.service';
import { CartService } from '../core/cart.service';
import { AddressDto, CreateOrderRequest, ShipmentMethod } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { apiError } from '../shared/util';

@Component({
  selector: 'app-checkout',
  imports: [CurrencyPipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatRadioModule, MatSelectModule, RouterLink],
  template: `
    <h1>Checkout</h1>
    @if (cart.loading()) {
      <p>Loading your cart…</p>
    } @else if (cart.items().length === 0) {
      <p data-testid="checkout-empty">Your cart is empty. <a routerLink="/products">Browse products</a></p>
    } @else {
      <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="checkout-form">
        <h2>Contact</h2>
        <div class="row">
          <mat-form-field><mat-label>First name</mat-label><input matInput formControlName="firstName" data-testid="checkout-first-name" /></mat-form-field>
          <mat-form-field><mat-label>Last name</mat-label><input matInput formControlName="lastName" data-testid="checkout-last-name" /></mat-form-field>
        </div>
        <div class="row">
          <mat-form-field>
            <mat-label>Email</mat-label>
            <input matInput type="email" formControlName="email" data-testid="checkout-email" />
            @if (signedIn) { <mat-hint>Your account email</mat-hint> }
          </mat-form-field>
          <mat-form-field><mat-label>Phone</mat-label><input matInput formControlName="phone" data-testid="checkout-phone" /></mat-form-field>
        </div>

        <h2>Shipment</h2>
        <mat-radio-group formControlName="shipmentMethod" class="methods" data-testid="shipment-method-group">
          <mat-radio-button value="COURIER" data-testid="shipment-method-COURIER">Courier</mat-radio-button>
          <mat-radio-button value="PARCEL_LOCKER" data-testid="shipment-method-PARCEL_LOCKER">Parcel locker</mat-radio-button>
          <mat-radio-button value="STORE_PICKUP" data-testid="shipment-method-STORE_PICKUP">Store pickup</mat-radio-button>
        </mat-radio-group>

        @switch (method()) {
          @case ('COURIER') {
            @if (saved().length) {
              <mat-form-field>
                <mat-label>Saved address</mat-label>
                <mat-select [value]="selectedAddressId()" (selectionChange)="pickAddress($event.value)" data-testid="saved-address-select">
                  @for (a of saved(); track a.id) {
                    <mat-option [value]="a.id" [attr.data-testid]="'saved-address-option-' + a.id">{{ a.label }} – {{ a.street }}, {{ a.city }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
            }
            <div formGroupName="address" class="addr">
              <mat-form-field><mat-label>Street</mat-label><input matInput formControlName="street" data-testid="checkout-street" /></mat-form-field>
              <div class="row">
                <mat-form-field><mat-label>Postal code</mat-label><input matInput formControlName="postalCode" data-testid="checkout-postal-code" /></mat-form-field>
                <mat-form-field><mat-label>City</mat-label><input matInput formControlName="city" data-testid="checkout-city" /></mat-form-field>
              </div>
              <mat-form-field><mat-label>Country</mat-label><input matInput formControlName="country" data-testid="checkout-country" /></mat-form-field>
            </div>
          }
          @case ('PARCEL_LOCKER') {
            <mat-form-field>
              <mat-label>Parcel locker code</mat-label>
              <input matInput formControlName="parcelLockerCode" data-testid="checkout-locker-code" />
            </mat-form-field>
          }
          @case ('STORE_PICKUP') { <p data-testid="checkout-pickup-info">You will pick up the order in the store.</p> }
        }

        <h2>Payment</h2>
        <p data-testid="checkout-payment">Fast payment. Unpaid orders are cancelled automatically after 24 hours.</p>

        <h2>Summary</h2>
        <ul data-testid="checkout-summary">
          @for (i of cart.items(); track i.productId) {
            <li data-testid="checkout-summary-item">{{ i.quantity }} × {{ i.name }} – {{ i.unitPrice * i.quantity | currency: 'PLN' }}</li>
          }
        </ul>
        <p>Total (final price is confirmed by the server): <b data-testid="checkout-total">{{ cart.total() | currency: 'PLN' }}</b></p>

        @if (error(); as e) {
          <p class="error" role="alert" data-testid="checkout-error">{{ e }}
            @if (errorCode() === 'EMAIL_TAKEN') {
              <a routerLink="/login" data-testid="checkout-login">Log in</a>
            } @else if (cartCanFix.includes(errorCode())) {
              <a routerLink="/cart" data-testid="checkout-back-to-cart">Fix your cart</a>
            }
          </p>
        }
        <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="place-order">Place order</button>
      </form>
    }
  `,
  styles: `
    .form { display: flex; flex-direction: column; max-width: 40rem; }
    .row { display: flex; gap: 0.75rem; flex-wrap: wrap; } .row mat-form-field { flex: 1 1 12.5rem; }
    .addr { display: flex; flex-direction: column; }
    .methods { display: flex; flex-wrap: wrap; gap: 0.5rem; margin-bottom: 0.75rem; }
    .error { color: var(--mat-sys-error); }
  `,
})
export class Checkout {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ShopApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly cart = inject(CartService);
  protected readonly signedIn: boolean;

  protected readonly saved = signal<AddressDto[]>([]);
  protected readonly selectedAddressId = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly errorCode = signal('');
  /** Errors that changing the cart can solve. */
  protected readonly cartCanFix = ['INSUFFICIENT_STOCK', 'TOO_MANY_RESERVED_PIECES', 'BAD_REQUEST', 'NOT_FOUND'];

  protected readonly form = this.fb.nonNullable.group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', Validators.required],
    shipmentMethod: ['COURIER' as ShipmentMethod, Validators.required],
    parcelLockerCode: [''],
    address: this.fb.nonNullable.group({
      street: [''],
      city: [''],
      postalCode: [''],
      country: ['Poland'],
    }),
  });
  private readonly methodSig = signal<ShipmentMethod>('COURIER');
  protected readonly method = computed(() => this.methodSig());

  constructor() {
    inject(CartSyncService).refresh();
    this.form.controls.shipmentMethod.valueChanges.subscribe((m) => {
      this.methodSig.set(m);
      this.applyValidators(m);
    });
    this.applyValidators('COURIER');

    const u = this.auth.user();
    this.signedIn = !!u;
    if (u) {
      this.form.controls.email.disable(); // greyed out as in the profile; getRawValue() still includes it
      this.form.patchValue({ firstName: u.firstName, lastName: u.lastName, email: u.email, phone: u.phone });
      const pref = u.preferredShipmentMethod;
      if (pref) {
        this.form.patchValue({ shipmentMethod: pref });
      }
      if (u.lastParcelLockerCode) this.form.patchValue({ parcelLockerCode: u.lastParcelLockerCode });
      this.api.addresses().subscribe((list) => {
        this.saved.set(list);
        const def = list.find((a) => a.isDefault) ?? list[0];
        if (def) this.pickAddress(def.id);
      });
    }
  }

  protected pickAddress(id: number): void {
    const a = this.saved().find((x) => x.id === id);
    if (!a) return;
    this.selectedAddressId.set(id);
    this.form.controls.address.patchValue({ street: a.street, city: a.city, postalCode: a.postalCode, country: a.country });
  }

  private applyValidators(m: ShipmentMethod): void {
    const addr = this.form.controls.address.controls;
    for (const c of Object.values(addr)) {
      c.setValidators(m === 'COURIER' ? Validators.required : null);
      c.updateValueAndValidity({ emitEvent: false });
    }
    const locker = this.form.controls.parcelLockerCode;
    locker.setValidators(m === 'PARCEL_LOCKER' ? Validators.required : null);
    locker.updateValueAndValidity({ emitEvent: false });
  }

  protected submit(): void {
    if (this.form.invalid || this.busy()) return;
    const v = this.form.getRawValue();
    const req: CreateOrderRequest = {
      items: this.cart.items().map((i) => ({ productId: i.productId, quantity: i.quantity })),
      contact: { firstName: v.firstName, lastName: v.lastName, email: v.email, phone: v.phone },
      shipmentMethod: v.shipmentMethod,
      parcelLockerCode: v.shipmentMethod === 'PARCEL_LOCKER' ? v.parcelLockerCode : null,
      address: v.shipmentMethod === 'COURIER' ? v.address : null,
    };
    this.busy.set(true);
    this.error.set(null);
    this.api.createOrder(req).subscribe({
      next: (order) => {
        this.cart.clear();
        if (this.auth.isLoggedIn()) this.auth.refresh().subscribe({ error: () => undefined });
        this.router.navigate(['/order-confirmation', order.orderNumber], { state: { email: order.contact.email, paymentDueAt: order.paymentDueAt } });
      },
      error: (e) => {
        this.busy.set(false);
        const { code, message } = apiError(e);
        this.errorCode.set(code);
        this.error.set(message);
      },
    });
  }
}
