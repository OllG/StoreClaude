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
    <div class="layout">
    <nav class="categories" aria-label="Categories" data-testid="category-list">
      <h2>Categories</h2>
      <button type="button" [class.active]="category() === ''" [attr.aria-pressed]="category() === ''"
        (click)="pick('')" data-testid="category-option-all">All products</button>
      @for (c of categories(); track c) {
        <button type="button" [class.active]="category() === c" [attr.aria-pressed]="category() === c"
          (click)="pick(c)" [attr.data-testid]="'category-option-' + c">{{ c }}</button>
      }
    </nav>
    <div>
    <div class="filters">
      <mat-form-field>
        <mat-label>Search</mat-label>
        <input matInput [ngModel]="search()" (ngModelChange)="search.set($event)" (keyup.enter)="reload()" data-testid="product-search" />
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
    </div>
    </div>
  `,
  styles: `
    .layout { display: grid; grid-template-columns: 12.5rem minmax(0, 1fr); gap: 1.5rem; align-items: start; }
    .categories { display: flex; flex-direction: column; gap: 0.125rem; }
    .categories h2 { font-size: 1rem; margin: 0 0 0.5rem; }
    .categories button { border: 0; border-radius: 0.5rem; padding: 0.5rem 0.75rem; background: none; color: inherit; font: inherit; text-align: left; overflow-wrap: anywhere; cursor: pointer; }
    .categories button:hover { background: var(--mat-sys-surface-container-high); }
    .categories button.active { background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); font-weight: 500; }
    @media (max-width: 700px) {
      .layout { grid-template-columns: minmax(0, 1fr); }
      .layout { gap: 12px; }
      /* one row that scrolls sideways, so the products start higher */
      .categories { flex-direction: row; gap: 8px; overflow-x: auto; margin: 0 -12px; padding: 0 12px 4px; } .categories h2 { display: none; }
      .categories button { flex: none; min-height: 40px; border: 1px solid var(--mat-sys-outline-variant); border-radius: 20px; padding: 8px 16px; }
    }
    .filters { display: flex; flex-wrap: wrap; gap: 0.75rem; }
    @media (max-width: 600px) { .filters { flex-wrap: nowrap; gap: 10px; } .filters mat-form-field { flex: 1 1 0; min-width: 0; } }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(13.75rem, 1fr)); gap: 1rem; } @media (min-width: 2200px) { .grid { grid-template-columns: repeat(auto-fill, minmax(16.5rem, 1fr)); } }
    @media (max-width: 600px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; } }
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

  protected pick(category: string): void {
    this.category.set(category);
    this.reload();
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
