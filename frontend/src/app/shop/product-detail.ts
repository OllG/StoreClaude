import { CurrencyPipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { CartService, maxQuantity } from '../core/cart.service';
import { ProductDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { AddedToCart } from '../shared/added-to-cart';
import { ProductImage } from '../shared/product-image';
import { StockBadge } from '../shared/stock-badge';

@Component({
  selector: 'app-product-detail',
  imports: [CurrencyPipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink, ProductImage, StockBadge],
  template: `
    @if (product(); as p) {
      <div class="wrap" [attr.data-testid]="'product-detail-' + p.id">
        <div class="img"><app-product-image [src]="p.imageUrl" [alt]="p.name" /></div>
        <div>
          <h1 data-testid="product-name">{{ p.name }}</h1>
          <div class="cat" data-testid="product-category">{{ p.categories.join(', ') }}</div>
          <p class="price">
            <span data-testid="product-price">{{ p.price | currency: 'PLN' : 'symbol' : '1.2-2' }}</span>
            @if (p.discount) {
              <s data-testid="product-regular-price">{{ p.regularPrice | currency: 'PLN' : 'symbol' : '1.2-2' }}</s>
              <span class="sale" data-testid="discount-badge">Sale</span>
            }
          </p>
          <app-stock-badge [stock]="p.stock" [stockState]="p.stockState" />
          <p class="text" data-testid="product-description">{{ p.description }}</p>
          <div class="buy">
            <mat-form-field class="qty">
              <mat-label>Quantity</mat-label>
              <input matInput type="number" min="1" [max]="max(p.stock)" [ngModel]="qty()" (ngModelChange)="setQty($event, p)"
                [disabled]="p.stock <= 0" data-testid="product-quantity" />
            </mat-form-field>
            <button mat-flat-button (click)="add(p)" [disabled]="p.stock <= 0" data-testid="add-to-cart">Add to cart</button>
          </div>
          <a routerLink="/products">Back to products</a>
        </div>
      </div>
    } @else if (notFound()) {
      <p data-testid="product-not-found">This product is not available.</p>
    }
  `,
  styles: `
    .wrap { display: grid; grid-template-columns: minmax(15rem, 25rem) 1fr; gap: 1.5rem; }
    .img { height: 20rem; overflow: hidden; border-radius: 0.75rem; }
    .cat { color: var(--mat-sys-outline); }
    .price { font-size: 1.375rem; font-weight: 500; }
    .price s { color: var(--mat-sys-outline); font-size: 1rem; margin-left: 0.5rem; font-weight: 400; }
    .sale { margin-left: 0.5rem; background: #d1e7dd; color: #0f5132; border-radius: 0.625rem; padding: 0.0625rem 0.5rem; font-size: 0.75rem; }
    .text { max-width: 45rem; }
    .buy { display: flex; gap: 0.75rem; align-items: center; }
    .qty { width: 6.875rem; }
    @media (max-width: 700px) {
      .wrap { grid-template-columns: minmax(0, 1fr); gap: 8px; } .img { height: 240px; }
      .buy button { flex: 1; height: 56px; border-radius: 28px; }
    }
  `,
})
export class ProductDetail {
  private readonly api = inject(ShopApi);
  private readonly cart = inject(CartService);
  private readonly added = inject(AddedToCart);
  readonly id = input.required<string>();
  protected readonly product = signal<ProductDto | null>(null);
  protected readonly notFound = signal(false);
  protected readonly qty = signal(1);
  protected readonly max = maxQuantity;

  constructor() {
    effect(() => {
      this.notFound.set(false);
      this.api.product(Number(this.id())).subscribe({
        next: (p) => this.product.set(p),
        error: () => this.notFound.set(true),
      });
    });
  }

  protected setQty(v: number | null, p: ProductDto): void {
    const n = Math.floor(Number(v) || 1);
    this.qty.set(Math.max(1, Math.min(n, Math.max(maxQuantity(p.stock), 1))));
  }

  protected add(p: ProductDto): void {
    if (p.stock <= 0) return;
    const inCart = this.cart.add(p, this.qty());
    this.added.ask(p.name, inCart);
  }
}
