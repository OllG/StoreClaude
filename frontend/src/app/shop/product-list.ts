import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { Page, ProductDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { ProductCard } from '../shared/product-card';

@Component({
  selector: 'app-product-list',
  imports: [FormsModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatPaginatorModule, ProductCard],
  template: `
    <h1>Products</h1>
    <div class="filters">
      <mat-form-field>
        <mat-label>Search</mat-label>
        <input matInput [ngModel]="search()" (ngModelChange)="search.set($event)" (keyup.enter)="reload()" data-testid="product-search" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Category</mat-label>
        <mat-select [value]="category()" (selectionChange)="category.set($event.value); reload()" data-testid="product-category">
          <mat-option [value]="''" data-testid="category-option-all">All</mat-option>
          @for (c of categories(); track c) { <mat-option [value]="c" [attr.data-testid]="'category-option-' + c">{{ c }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field>
        <mat-label>Sort</mat-label>
        <mat-select [value]="sort()" (selectionChange)="sort.set($event.value); reload()" data-testid="product-sort">
          <mat-option value="name">Name</mat-option>
          <mat-option value="priceAsc">Price: low to high</mat-option>
          <mat-option value="priceDesc">Price: high to low</mat-option>
          <mat-option value="newest">Newest</mat-option>
        </mat-select>
      </mat-form-field>
    </div>
    <div class="grid" data-testid="product-grid">
      @for (p of page()?.content ?? []; track p.id) { <app-product-card [product]="p" /> }
    </div>
    @if (page(); as pg) {
      @if (pg.content.length === 0) { <p data-testid="no-products">No products found.</p> }
      <mat-paginator
        data-testid="product-paginator"
        [length]="pg.totalElements" [pageSize]="pg.size" [pageIndex]="pg.page" [pageSizeOptions]="[12, 24, 48]"
        (page)="onPage($event)" />
    }
  `,
  styles: `
    .filters { display: flex; flex-wrap: wrap; gap: 12px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 16px; }
  `,
})
export class ProductList {
  private readonly api = inject(ShopApi);
  /** `?q=` comes from the toolbar search (component input binding). */
  readonly q = input<string>();
  protected readonly search = signal('');
  protected readonly category = signal('');
  protected readonly sort = signal('name');
  protected readonly categories = signal<string[]>([]);
  protected readonly page = signal<Page<ProductDto> | null>(null);
  private pageIndex = 0;
  private pageSize = 12;

  constructor() {
    this.api.categories().subscribe((c) => this.categories.set(c));
    effect(() => {
      // q is the only dependency: load() reads the filter signals, which must not re-run this.
      const q = this.q() ?? '';
      untracked(() => {
        this.search.set(q);
        this.reload();
      });
    });
  }

  protected reload(): void {
    this.pageIndex = 0;
    this.load();
  }

  protected onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.pageSize = e.pageSize;
    this.load();
  }

  private load(): void {
    this.api
      .products({ q: this.search(), category: this.category(), sort: this.sort(), page: this.pageIndex, size: this.pageSize })
      .subscribe((p) => this.page.set(p));
  }
}
