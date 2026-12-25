import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { OrderDto } from '../core/models';
import { CANCEL_PATH_TEXT, CancelPath } from './order-actions';

@Component({
  selector: 'app-cancel-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Cancel order {{ data.order.orderNumber }}</h2>
    <mat-dialog-content class="adm-form" data-testid="cancel-dialog">
      <p data-testid="cancel-path-info">{{ info }}</p>
      <mat-form-field>
        <mat-label>Cancellation reason</mat-label>
        <textarea matInput rows="3" [ngModel]="reason()" (ngModelChange)="reason.set($event)" data-testid="cancel-reason"></textarea>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="cancel-dialog-close">Back</button>
      <button mat-flat-button color="warn" [mat-dialog-close]="reason().trim()" [disabled]="!reason().trim()" data-testid="cancel-confirm">Cancel order</button>
    </mat-dialog-actions>
  `,
})
export class CancelDialog {
  protected readonly data = inject<{ order: OrderDto; path: CancelPath }>(MAT_DIALOG_DATA);
  protected readonly reason = signal('');
  protected readonly info = CANCEL_PATH_TEXT[this.data.path];
}

@Component({
  selector: 'app-receive-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Received &amp; inspected</h2>
    <mat-dialog-content class="adm-form" data-testid="receive-dialog">
      @if (data.warning) {
        <p class="adm-error" data-testid="receive-warning">No return tracking number has been recorded for this parcel.</p>
      }
      <p>Quantity to put back in stock per item (leave out damaged items).</p>
      @for (i of data.order.items; track i.id) {
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>{{ i.productName }} (ordered {{ i.quantity }})</mat-label>
          <input matInput type="number" required min="0" [max]="i.quantity" [ngModel]="qty()[i.id]" (ngModelChange)="set(i.id, $event)"
            [attr.data-testid]="'receive-qty-' + i.id" />
        </mat-form-field>
      }
      <mat-form-field>
        <mat-label>Note (optional)</mat-label>
        <input matInput [ngModel]="note()" (ngModelChange)="note.set($event)" data-testid="receive-note" />
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="receive-dialog-close">Back</button>
      <button mat-flat-button [mat-dialog-close]="result()" [disabled]="!valid()" data-testid="receive-confirm">Confirm</button>
    </mat-dialog-actions>
  `,
})
export class ReceiveDialog {
  protected readonly data = inject<{ order: OrderDto; warning: boolean }>(MAT_DIALOG_DATA);
  protected readonly qty = signal<Record<number, number | null>>(Object.fromEntries(this.data.order.items.map((i) => [i.id, i.quantity])));
  protected readonly note = signal('');
  protected set(id: number, v: number | null) {
    this.qty.update((q) => ({ ...q, [id]: v }));
  }
  protected readonly valid = computed(() =>
    this.data.order.items.every((i) => {
      // Number(null) is 0, so a blank field has to be rejected first.
      const v = this.qty()[i.id] ?? NaN;
      return Number.isInteger(v) && v >= 0 && v <= i.quantity;
    }),
  );
  protected readonly result = computed(() => ({
    items: this.data.order.items.map((i) => ({ orderItemId: i.id, restockQuantity: Number(this.qty()[i.id]) })),
    note: this.note().trim() || undefined,
  }));
}

@Component({
  selector: 'app-refund-dialog',
  imports: [CurrencyPipe, FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Refund sent</h2>
    <mat-dialog-content class="adm-form" data-testid="refund-dialog">
      <p>Order total: {{ data.order.totalAmount | currency: 'PLN' }}</p>
      <mat-form-field>
        <mat-label>Amount</mat-label>
        <input matInput type="number" min="0" step="0.01" [ngModel]="amount()" (ngModelChange)="amount.set($event)" data-testid="refund-amount" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Reference</mat-label>
        <input matInput [ngModel]="reference()" (ngModelChange)="reference.set($event)" data-testid="refund-reference" />
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="refund-dialog-close">Back</button>
      <button mat-flat-button [mat-dialog-close]="{ amount: +amount(), reference: reference().trim() }"
        [disabled]="!reference().trim() || !(+amount() >= 0)" data-testid="refund-confirm">Confirm refund</button>
    </mat-dialog-actions>
  `,
})
export class RefundDialog {
  protected readonly data = inject<{ order: OrderDto }>(MAT_DIALOG_DATA);
  protected readonly amount = signal<number>(this.data.order.totalAmount);
  protected readonly reference = signal('');
}

@Component({
  selector: 'app-edit-contact-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Edit contact and delivery details</h2>
    <mat-dialog-content class="adm-form" data-testid="contact-dialog">
      <mat-form-field><mat-label>First name</mat-label><input matInput [(ngModel)]="f.firstName" data-testid="contact-first-name" /></mat-form-field>
      <mat-form-field><mat-label>Last name</mat-label><input matInput [(ngModel)]="f.lastName" data-testid="contact-last-name" /></mat-form-field>
      <mat-form-field><mat-label>Email</mat-label><input matInput [(ngModel)]="f.email" data-testid="contact-email" /></mat-form-field>
      <mat-form-field><mat-label>Phone</mat-label><input matInput [(ngModel)]="f.phone" data-testid="contact-phone" /></mat-form-field>
      @if (data.order.shipmentMethod === 'COURIER') {
        <mat-form-field><mat-label>Street</mat-label><input matInput [(ngModel)]="a.street" data-testid="contact-street" /></mat-form-field>
        <mat-form-field><mat-label>Postal code</mat-label><input matInput [(ngModel)]="a.postalCode" data-testid="contact-postal-code" /></mat-form-field>
        <mat-form-field><mat-label>City</mat-label><input matInput [(ngModel)]="a.city" data-testid="contact-city" /></mat-form-field>
        <mat-form-field><mat-label>Country</mat-label><input matInput [(ngModel)]="a.country" data-testid="contact-country" /></mat-form-field>
      }
      @if (data.order.shipmentMethod === 'PARCEL_LOCKER') {
        <mat-form-field><mat-label>Parcel locker code</mat-label><input matInput [(ngModel)]="locker" data-testid="contact-locker" /></mat-form-field>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="contact-dialog-close">Back</button>
      <button mat-flat-button [mat-dialog-close]="result()" [disabled]="!f.email.trim() || !f.firstName.trim()" data-testid="contact-save">Save</button>
    </mat-dialog-actions>
  `,
})
export class EditContactDialog {
  protected readonly data = inject<{ order: OrderDto }>(MAT_DIALOG_DATA);
  protected f = { ...this.data.order.contact };
  protected a = { street: '', city: '', postalCode: '', country: '', ...(this.data.order.shippingAddress ?? {}) };
  protected locker = this.data.order.parcelLockerCode ?? '';
  protected result() {
    const m = this.data.order.shipmentMethod;
    return {
      contact: { ...this.f },
      address: m === 'COURIER' ? { ...this.a } : undefined,
      parcelLockerCode: m === 'PARCEL_LOCKER' ? this.locker.trim() : undefined,
    };
  }
}
