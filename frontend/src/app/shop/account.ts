import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { AddressDto, ShipmentMethod } from '../core/models';
import { ShopApi } from '../core/shop-api.service';

@Component({
  selector: 'app-account',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule, MatSelectModule, RouterLink],
  template: `
    <h1>My account</h1>
    <h2>Profile and shipment preference</h2>
    <form [formGroup]="profile" (ngSubmit)="saveProfile()" class="form" data-testid="profile-form">
      <mat-form-field><mat-label>Email</mat-label><input matInput [value]="auth.user()?.email ?? ''" disabled data-testid="profile-email" /></mat-form-field>
      <mat-form-field><mat-label>First name</mat-label><input matInput formControlName="firstName" data-testid="profile-first-name" /></mat-form-field>
      <mat-form-field><mat-label>Last name</mat-label><input matInput formControlName="lastName" data-testid="profile-last-name" /></mat-form-field>
      <mat-form-field><mat-label>Phone</mat-label><input matInput formControlName="phone" data-testid="profile-phone" /></mat-form-field>
      <mat-form-field>
        <mat-label>Preferred shipment method</mat-label>
        <mat-select formControlName="preferredShipmentMethod" data-testid="profile-shipment-method">
          <mat-option [value]="null">No preference</mat-option>
          <mat-option value="COURIER" data-testid="profile-shipment-option-COURIER">Courier</mat-option>
          <mat-option value="PARCEL_LOCKER" data-testid="profile-shipment-option-PARCEL_LOCKER">Parcel locker</mat-option>
          <mat-option value="STORE_PICKUP" data-testid="profile-shipment-option-STORE_PICKUP">Store pickup</mat-option>
        </mat-select>
      </mat-form-field>
      <mat-form-field><mat-label>Parcel locker code</mat-label><input matInput formControlName="lastParcelLockerCode" data-testid="profile-locker-code" /></mat-form-field>
      <button mat-flat-button type="submit" [disabled]="profile.invalid" data-testid="profile-save">Save profile</button>
    </form>

    <p><a mat-stroked-button routerLink="/change-password" data-testid="account-change-password">Change password</a></p>

    <h2>Addresses</h2>
    <ul class="addresses" data-testid="address-list">
      @for (a of addresses(); track a.id) {
        <li [attr.data-testid]="'address-' + a.id">
          <span data-testid="address-label"><b>{{ a.label }}</b></span>
          <span data-testid="address-text">{{ a.street }}, {{ a.postalCode }} {{ a.city }}, {{ a.country }}</span>
          @if (a.isDefault) { <span class="def" data-testid="address-default-badge">Default</span> }
          <button mat-button (click)="edit(a)" data-testid="address-edit">Edit</button>
          <button mat-button (click)="remove(a)" data-testid="address-delete">Delete</button>
        </li>
      } @empty { <li data-testid="address-empty">No saved addresses.</li> }
    </ul>
    <form [formGroup]="addr" (ngSubmit)="saveAddress()" class="form" data-testid="address-form">
      <h3>{{ editingId() ? 'Edit address' : 'Add address' }}</h3>
      <mat-form-field><mat-label>Label</mat-label><input matInput formControlName="label" data-testid="address-input-label" /></mat-form-field>
      <mat-form-field><mat-label>Street</mat-label><input matInput formControlName="street" data-testid="address-input-street" /></mat-form-field>
      <mat-form-field><mat-label>Postal code</mat-label><input matInput formControlName="postalCode" data-testid="address-input-postal-code" /></mat-form-field>
      <mat-form-field><mat-label>City</mat-label><input matInput formControlName="city" data-testid="address-input-city" /></mat-form-field>
      <mat-form-field><mat-label>Country</mat-label><input matInput formControlName="country" data-testid="address-input-country" /></mat-form-field>
      <mat-checkbox formControlName="isDefault" data-testid="address-input-default">Default address</mat-checkbox>
      <div>
        <button mat-flat-button type="submit" [disabled]="addr.invalid" data-testid="address-save">{{ editingId() ? 'Update address' : 'Add address' }}</button>
        @if (editingId()) { <button mat-button type="button" (click)="resetForm()" data-testid="address-cancel-edit">Cancel</button> }
      </div>
    </form>
  `,
  styles: `
    .form { display: flex; flex-direction: column; max-width: 25rem; }
    .addresses { list-style: none; padding: 0; } .addresses li { display: flex; gap: 0.75rem; align-items: center; flex-wrap: wrap; padding: 0.25rem 0; }
    .def { background: #d1e7dd; color: #0f5132; border-radius: 0.625rem; padding: 0.0625rem 0.5rem; font-size: 0.75rem; }
  `,
})
export class Account {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ShopApi);
  private readonly snack = inject(MatSnackBar);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly addresses = signal<AddressDto[]>([]);
  protected readonly editingId = signal<number | null>(null);

  protected readonly profile = this.fb.group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    phone: ['', Validators.required],
    preferredShipmentMethod: [null as ShipmentMethod | null],
    lastParcelLockerCode: [''],
  });
  protected readonly addr = this.fb.group({
    label: ['', Validators.required],
    street: ['', Validators.required],
    postalCode: ['', Validators.required],
    city: ['', Validators.required],
    country: ['Poland', Validators.required],
    isDefault: [false],
  });

  constructor() {
    const u = this.auth.user();
    if (u) this.fillProfile(u);
    this.auth.refresh().subscribe((fresh) => this.fillProfile(fresh));
    this.loadAddresses();
  }

  private fillProfile(u: NonNullable<ReturnType<AuthService['user']>>): void {
    this.profile.patchValue({
      firstName: u.firstName,
      lastName: u.lastName,
      phone: u.phone,
      preferredShipmentMethod: u.preferredShipmentMethod,
      lastParcelLockerCode: u.lastParcelLockerCode ?? '',
    });
  }

  private loadAddresses(): void {
    this.api.addresses().subscribe((a) => this.addresses.set(a));
  }

  protected saveProfile(): void {
    const v = this.profile.getRawValue();
    this.api.updateMe({ ...v, lastParcelLockerCode: v.lastParcelLockerCode || null }).subscribe((u) => {
      this.auth.setUser(u);
      this.snack.open('Profile saved', undefined, { duration: 2000 });
    });
  }

  protected edit(a: AddressDto): void {
    this.editingId.set(a.id);
    this.addr.setValue({ label: a.label, street: a.street, postalCode: a.postalCode, city: a.city, country: a.country, isDefault: a.isDefault });
  }

  protected resetForm(): void {
    this.editingId.set(null);
    this.addr.reset({ label: '', street: '', postalCode: '', city: '', country: 'Poland', isDefault: false });
  }

  protected saveAddress(): void {
    if (this.addr.invalid) return;
    const body = this.addr.getRawValue();
    const id = this.editingId();
    const req = id ? this.api.updateAddress(id, body) : this.api.addAddress(body);
    req.subscribe(() => {
      this.resetForm();
      this.loadAddresses();
    });
  }

  protected remove(a: AddressDto): void {
    this.api.deleteAddress(a.id).subscribe(() => this.loadAddresses());
  }
}
