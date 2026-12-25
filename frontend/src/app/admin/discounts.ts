import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { EMPTY, expand, filter, reduce } from 'rxjs';
import { AdminApi } from '../core/admin-api.service';
import { AdminProductDto, DiscountDto, DiscountRequest, DiscountType } from '../core/models';
import { apiError } from '../shared/util';

/** ISO instant -> value for <input type="datetime-local"> in local time. */
export function toLocalInput(iso: string | null | undefined): string {
  if (!iso) return '';
  const d = new Date(iso);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

@Component({
  selector: 'app-discount-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>{{ data.discount ? 'Edit discount' : 'New discount' }}</h2>
    <mat-dialog-content class="adm-form" data-testid="discount-form">
      <mat-form-field>
        <mat-label>Product</mat-label>
        <mat-select [value]="productId()" (selectionChange)="productId.set($event.value)" data-testid="discount-product">
          @for (p of products(); track p.id) { <mat-option [value]="p.id" [attr.data-testid]="'discount-product-option-' + p.id">{{ p.name }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field>
        <mat-label>Type</mat-label>
        <mat-select [value]="type()" (selectionChange)="type.set($event.value)" data-testid="discount-type">
          <mat-option value="PERCENT" data-testid="discount-type-PERCENT">Percent</mat-option>
          <mat-option value="PRICE" data-testid="discount-type-PRICE">Fixed price</mat-option>
        </mat-select>
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ type() === 'PERCENT' ? 'Percent off' : 'Discounted price' }}</mat-label>
        <input matInput type="number" min="0" step="0.01" [ngModel]="value()" (ngModelChange)="value.set($event)" data-testid="discount-value" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Starts at</mat-label>
        <input matInput type="datetime-local" [ngModel]="startsAt()" (ngModelChange)="startsAt.set($event)" data-testid="discount-starts-at" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Ends at</mat-label>
        <input matInput type="datetime-local" [ngModel]="endsAt()" (ngModelChange)="endsAt.set($event)" data-testid="discount-ends-at" />
      </mat-form-field>
      @if (error()) { <p class="adm-error" role="alert" data-testid="discount-error">{{ error() }}</p> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="discount-cancel">Cancel</button>
      <button mat-flat-button [disabled]="!valid() || busy()" (click)="save()" data-testid="discount-save">Save</button>
    </mat-dialog-actions>
  `,
})
export class DiscountDialog {
  private readonly api = inject(AdminApi);
  private readonly ref = inject(MatDialogRef<DiscountDialog, DiscountDto>);
  protected readonly data = inject<{ discount: DiscountDto | null }>(MAT_DIALOG_DATA);
  protected readonly products = signal<AdminProductDto[]>([]);
  protected readonly productId = signal<number | null>(this.data.discount?.productId ?? null);
  protected readonly type = signal<DiscountType>(this.data.discount?.type ?? 'PERCENT');
  protected readonly value = signal<number | null>(this.data.discount?.value ?? null);
  protected readonly startsAt = signal(toLocalInput(this.data.discount?.startsAt ?? new Date().toISOString()));
  protected readonly endsAt = signal(toLocalInput(this.data.discount?.endsAt));
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly valid = computed(() => {
    const v = Number(this.value());
    const okValue = this.value() !== null && v > 0 && (this.type() !== 'PERCENT' || v < 100);
    return this.productId() !== null && okValue && !!this.startsAt() && !!this.endsAt() && new Date(this.endsAt()) > new Date(this.startsAt());
  });

  constructor() {
    // The API caps a page at 100, so follow all pages; otherwise products past the first 100 can't be discounted.
    this.api
      .products({ page: 0, size: 100 })
      .pipe(
        expand((p) => (p.page + 1 < p.totalPages ? this.api.products({ page: p.page + 1, size: 100 }) : EMPTY)),
        reduce((all, p) => all.concat(p.content), [] as AdminProductDto[]),
      )
      .subscribe((all) => this.products.set(all.filter((x) => x.status !== 'INACTIVE' || x.id === this.data.discount?.productId)));
  }

  protected save() {
    const req: DiscountRequest = {
      productId: this.productId()!,
      type: this.type(),
      value: Number(this.value()),
      startsAt: new Date(this.startsAt()).toISOString(),
      endsAt: new Date(this.endsAt()).toISOString(),
    };
    this.error.set(null);
    this.busy.set(true);
    const d = this.data.discount;
    (d ? this.api.updateDiscount(d.id, req) : this.api.createDiscount(req)).subscribe({
      next: (r) => this.ref.close(r),
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}

@Component({
  selector: 'app-discounts',
  imports: [CurrencyPipe, DatePipe, FormsModule, MatButtonModule],
  template: `
    <h1>Discounts</h1>
    <div class="adm-toolbar">
      <button mat-flat-button (click)="open(null)" data-testid="discount-add">Add discount</button>
    </div>
    @if (list().length === 0) { <p class="adm-muted" data-testid="discounts-empty">No discounts.</p> }
    @else {
      <table class="adm-table" data-testid="discounts-table">
        <thead><tr><th>Product</th><th>Discount</th><th>From</th><th>To</th><th>State</th><th>By</th><th></th></tr></thead>
        <tbody>
          @for (d of list(); track d.id) {
            <tr [attr.data-testid]="'discount-row-' + d.id" [attr.data-product-name]="d.productName">
              <td data-testid="discount-row-product">{{ d.productName }}</td>
              <td data-label="Discount" data-testid="discount-row-value">@if (d.type === 'PERCENT') { {{ d.value }}% } @else { {{ d.value | currency: 'PLN' }} }</td>
              <td data-label="From">{{ d.startsAt | date: 'short' }}</td>
              <td data-label="To">{{ d.endsAt | date: 'short' }}</td>
              <td data-label="State" data-testid="discount-row-active" [attr.data-active]="d.active">{{ d.active ? 'Active' : 'Not active' }}</td>
              <td data-label="By">{{ d.createdBy }}</td>
              <td>
                <button mat-button (click)="open(d)" data-testid="discount-edit">Edit</button>
                <button mat-button color="warn" (click)="remove(d)" data-testid="discount-delete">Delete</button>
              </td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class Discounts {
  private readonly api = inject(AdminApi);
  private readonly dialog = inject(MatDialog);
  protected readonly list = signal<DiscountDto[]>([]);
  constructor() {
    this.reload();
  }
  private reload() {
    this.api.discounts().subscribe((l) => this.list.set(l));
  }
  protected open(d: DiscountDto | null) {
    this.dialog
      .open(DiscountDialog, { data: { discount: d } })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe(() => this.reload());
  }
  protected remove(d: DiscountDto) {
    this.api.deleteDiscount(d.id).subscribe(() => this.reload());
  }
}
