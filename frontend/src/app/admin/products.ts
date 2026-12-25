import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { filter } from 'rxjs';
import { AdminApi } from '../core/admin-api.service';
import { AdminProductDto, Page, ProductRequest, ProductStatus } from '../core/models';

export const PRODUCT_STATUS_HELP: Record<ProductStatus, string> = {
  ACTIVE: 'Visible in the shop and on sale.',
  PHASING_OUT: 'Keeps selling while stock lasts, and becomes INACTIVE automatically when the stock reaches 0.',
  INACTIVE: 'Hidden from the shop and cannot be bought. Products are never deleted.',
};
const STATUSES: ProductStatus[] = ['ACTIVE', 'PHASING_OUT', 'INACTIVE'];

@Component({
  selector: 'app-product-form-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>{{ data.product ? 'Edit product' : 'New product' }}</h2>
    <mat-dialog-content class="adm-form" data-testid="product-dialog">
      <mat-form-field><mat-label>Name</mat-label><input matInput [(ngModel)]="f.name" data-testid="product-input-name" /></mat-form-field>
      <mat-form-field><mat-label>Description</mat-label><textarea matInput rows="3" [(ngModel)]="f.description" data-testid="product-input-description"></textarea></mat-form-field>
      <mat-form-field><mat-label>Image URL (optional)</mat-label><input matInput [(ngModel)]="f.imageUrl" data-testid="product-input-image-url" /></mat-form-field>
      <mat-form-field>
        <mat-label>Categories</mat-label>
        <mat-select multiple [(ngModel)]="f.categories" data-testid="product-categories">
          @for (c of categories(); track c) { <mat-option [value]="c">{{ c }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <div class="new-category">
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>New category</mat-label>
          <input matInput maxlength="100" [(ngModel)]="newCategory" (keydown.enter)="addCategory()" data-testid="product-input-category" />
        </mat-form-field>
        <button mat-stroked-button type="button" (click)="addCategory()" [disabled]="!newCategory.trim()" data-testid="product-category-add">Add</button>
      </div>
      <mat-form-field><mat-label>Regular price</mat-label><input matInput type="number" min="0" step="0.01" [(ngModel)]="f.regularPrice" data-testid="product-input-price" /></mat-form-field>
      <mat-form-field><mat-label>Cost price</mat-label><input matInput type="number" min="0" step="0.01" [(ngModel)]="f.costPrice" data-testid="product-input-cost" /></mat-form-field>
      @if (!data.product) {
        <mat-form-field><mat-label>Initial stock</mat-label><input matInput type="number" min="0" step="1" [(ngModel)]="f.stock" data-testid="product-input-stock" /></mat-form-field>
      }
      <mat-form-field><mat-label>Low stock threshold</mat-label><input matInput type="number" min="0" step="1" [(ngModel)]="f.lowStockThreshold" data-testid="product-input-threshold" /></mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="product-cancel">Cancel</button>
      <button mat-flat-button [mat-dialog-close]="result()" [disabled]="!valid()" data-testid="product-save">Save</button>
    </mat-dialog-actions>
  `,
  styles: `.new-category { display: flex; gap: 0.5rem; align-items: center; margin-bottom: 1rem; } .new-category mat-form-field { flex: 1; }`,
})
export class ProductFormDialog {
  protected readonly data = inject<{ product: AdminProductDto | null }>(MAT_DIALOG_DATA);
  protected f = {
    name: this.data.product?.name ?? '',
    description: this.data.product?.description ?? '',
    imageUrl: this.data.product?.imageUrl ?? '',
    categories: [...(this.data.product?.categories ?? [])],
    regularPrice: this.data.product?.regularPrice ?? (null as number | null),
    costPrice: this.data.product?.costPrice ?? (null as number | null),
    stock: 0,
    lowStockThreshold: this.data.product?.lowStockThreshold ?? 5,
  };
  protected newCategory = '';
  protected readonly categories = signal<string[]>(this.data.product?.categories ?? []);

  constructor() {
    inject(AdminApi)
      .categories()
      .subscribe((all) => this.categories.update((mine) => [...new Set([...all.map((c) => c.name), ...mine])]));
  }

  /** Adds the typed name to the choice; the server creates it when the product is saved. */
  protected addCategory(): void {
    const name = this.newCategory.trim();
    if (!name) return;
    const existing = this.categories().find((c) => c.toLowerCase() === name.toLowerCase());
    if (!existing) this.categories.update((all) => [...all, name]);
    if (!this.f.categories.includes(existing ?? name)) this.f.categories = [...this.f.categories, existing ?? name];
    this.newCategory = '';
  }

  protected valid() {
    const f = this.f;
    return !!(f.name.trim() && f.categories.length && f.regularPrice !== null && +f.regularPrice >= 0 && f.costPrice !== null && +f.costPrice >= 0 && +f.stock >= 0 && +f.lowStockThreshold >= 0);
  }
  protected result(): ProductRequest {
    const f = this.f;
    const r: ProductRequest = {
      name: f.name.trim(),
      description: f.description.trim(),
      imageUrl: f.imageUrl.trim() || null,
      categories: f.categories,
      regularPrice: +f.regularPrice!,
      costPrice: +f.costPrice!,
      lowStockThreshold: +f.lowStockThreshold,
    };
    if (!this.data.product) r.stock = +f.stock;
    return r;
  }
}

@Component({
  selector: 'app-product-status-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>Status of {{ data.product.name }}</h2>
    <mat-dialog-content class="adm-form" data-testid="status-dialog">
      <mat-form-field>
        <mat-label>Status</mat-label>
        <mat-select [value]="status()" (selectionChange)="status.set($event.value)" data-testid="status-select">
          @for (s of statuses; track s) { <mat-option [value]="s" [attr.data-testid]="'status-option-' + s">{{ s }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <p data-testid="status-help">{{ help[status()] }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="status-cancel">Cancel</button>
      <button mat-flat-button [mat-dialog-close]="status()" [disabled]="status() === data.product.status" data-testid="status-confirm">Change status</button>
    </mat-dialog-actions>
  `,
})
export class ProductStatusDialog {
  protected readonly data = inject<{ product: AdminProductDto }>(MAT_DIALOG_DATA);
  protected readonly status = signal<ProductStatus>(this.data.product.status);
  protected readonly statuses = STATUSES;
  protected readonly help = PRODUCT_STATUS_HELP;
}

@Component({
  selector: 'app-product-price-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Regular price of {{ data.product.name }}</h2>
    <mat-dialog-content class="adm-form" data-testid="price-dialog">
      <mat-form-field>
        <mat-label>Regular price</mat-label>
        <input matInput type="number" min="0" step="0.01" [ngModel]="price()" (ngModelChange)="price.set($event)" data-testid="price-input" />
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="price-cancel">Cancel</button>
      <button mat-flat-button [mat-dialog-close]="Number(price())" [disabled]="price() === null || !(Number(price()) >= 0)" data-testid="price-confirm">Change price</button>
    </mat-dialog-actions>
  `,
})
export class ProductPriceDialog {
  protected readonly data = inject<{ product: AdminProductDto }>(MAT_DIALOG_DATA);
  protected readonly price = signal<number | null>(this.data.product.regularPrice);
  protected readonly Number = Number;
}

@Component({
  selector: 'app-products',
  imports: [CurrencyPipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatPaginatorModule, MatSelectModule],
  template: `
    <h1>Products</h1>
    <div class="adm-toolbar">
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Search</mat-label>
        <input matInput [(ngModel)]="q" (keyup.enter)="reload(true)" data-testid="products-search" />
      </mat-form-field>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Status</mat-label>
        <mat-select [value]="status()" (selectionChange)="status.set($event.value); reload(true)" data-testid="products-status-filter">
          <mat-option value="">Any</mat-option>
          @for (s of statuses; track s) { <mat-option [value]="s" [attr.data-testid]="'products-status-option-' + s">{{ s }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <button mat-stroked-button (click)="reload(true)" data-testid="products-search-submit">Search</button>
      <button mat-flat-button (click)="edit(null)" data-testid="product-add">Add product</button>
    </div>
    @if (data(); as d) {
      @if (d.content.length === 0) { <p class="adm-muted" data-testid="products-empty">No products found.</p> }
      @else {
        <table class="adm-table" data-testid="products-table">
          <thead><tr><th>Name</th><th>Status</th><th>Stock</th><th>Sold</th><th>Cost</th><th>Regular price</th><th>Price now</th><th></th></tr></thead>
          <tbody>
            @for (p of d.content; track p.id) {
              <tr [attr.data-testid]="'product-row-' + p.id" [attr.data-product-name]="p.name" [attr.data-status]="p.status">
                <td data-testid="product-row-name">{{ p.name }}</td>
                <td data-label="Status" data-testid="product-row-status">{{ p.status }}</td>
                <td data-label="Stock" data-testid="product-row-stock">{{ p.stock }}</td>
                <td data-label="Sold" data-testid="product-row-sold">{{ p.soldCount }}</td>
                <td data-label="Cost">{{ p.costPrice | currency: 'PLN' }}</td>
                <td data-label="Regular price" data-testid="product-row-regular-price">{{ p.regularPrice | currency: 'PLN' }}</td>
                <td data-label="Price now" data-testid="product-row-price">{{ p.price | currency: 'PLN' }}@if (p.discount) { <span class="adm-chip warn" data-testid="product-row-discount">discount</span> }</td>
                <td>
                  <button mat-button (click)="edit(p)" data-testid="product-edit">Edit</button>
                  <button mat-button (click)="changeStatus(p)" data-testid="product-status">Status</button>
                  <button mat-button (click)="changePrice(p)" data-testid="product-price">Price</button>
                </td>
              </tr>
            }
          </tbody>
        </table>
        <mat-paginator [length]="d.totalElements" [pageSize]="size" [pageIndex]="d.page" [pageSizeOptions]="[10, 20, 50]"
          (page)="onPage($event)" data-testid="products-paginator" />
      }
    }
  `,
})
export class Products {
  private readonly api = inject(AdminApi);
  private readonly dialog = inject(MatDialog);
  protected readonly statuses = STATUSES;
  protected readonly data = signal<Page<AdminProductDto> | null>(null);
  protected readonly status = signal<ProductStatus | ''>('');
  protected q = '';
  protected size = 20;
  private page = 0;
  constructor() {
    this.reload();
  }
  protected onPage(e: PageEvent) {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }
  protected reload(reset = false) {
    if (reset) this.page = 0;
    this.api.products({ q: this.q.trim(), status: this.status(), page: this.page, size: this.size }).subscribe((d) => this.data.set(d));
  }
  private replace(n: AdminProductDto) {
    this.data.update((d) => (d ? { ...d, content: d.content.map((x) => (x.id === n.id ? n : x)) } : d));
  }
  protected edit(p: AdminProductDto | null) {
    this.dialog
      .open(ProductFormDialog, { data: { product: p } })
      .afterClosed()
      .pipe(filter((r): r is ProductRequest => !!r))
      .subscribe((r) => {
        if (p) this.api.updateProduct(p.id, r).subscribe((n) => this.replace(n));
        else this.api.createProduct(r).subscribe(() => this.reload(true));
      });
  }
  protected changeStatus(p: AdminProductDto) {
    this.dialog
      .open(ProductStatusDialog, { data: { product: p } })
      .afterClosed()
      .pipe(filter((r): r is ProductStatus => !!r))
      .subscribe((s) => this.api.setProductStatus(p.id, s).subscribe((n) => this.replace(n)));
  }
  protected changePrice(p: AdminProductDto) {
    this.dialog
      .open(ProductPriceDialog, { data: { product: p } })
      .afterClosed()
      .pipe(filter((r) => typeof r === 'number'))
      .subscribe((price: number) => this.api.setProductPrice(p.id, price).subscribe((n) => this.replace(n)));
  }
}
