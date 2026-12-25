import { CurrencyPipe } from '@angular/common';
import { Component, inject, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { CartService } from '../core/cart.service';
import { ProductDto } from '../core/models';
import { ProductImage } from './product-image';
import { StockBadge } from './stock-badge';

@Component({
  selector: 'app-product-card',
  imports: [CurrencyPipe, MatButtonModule, MatCardModule, RouterLink, ProductImage, StockBadge],
  template: `
    @let p = product();
    <mat-card class="card" [attr.data-testid]="'product-card-' + p.id" [attr.data-product-name]="p.name">
      <a [routerLink]="['/products', p.id]" class="img" data-testid="product-link">
        <app-product-image [src]="p.imageUrl" [alt]="p.name" />
      </a>
      <mat-card-content>
        <a [routerLink]="['/products', p.id]" class="name" data-testid="product-name">{{ p.name }}</a>
        <div class="cat">{{ p.category }}</div>
        <div class="price">
          <span data-testid="product-price">{{ p.price | currency: 'PLN' : 'symbol' : '1.2-2' }}</span>
          @if (p.discount) {
            <s class="old" data-testid="product-regular-price">{{ p.regularPrice | currency: 'PLN' : 'symbol' : '1.2-2' }}</s>
            <span class="sale" data-testid="discount-badge">Sale</span>
          }
        </div>
        <app-stock-badge [stock]="p.stock" [stockState]="p.stockState" />
      </mat-card-content>
      <mat-card-actions>
        <button mat-flat-button data-testid="add-to-cart" [disabled]="p.stock <= 0" (click)="add()">Add to cart</button>
      </mat-card-actions>
    </mat-card>
  `,
  styles: `
    .card { height: 100%; display: flex; flex-direction: column; }
    .img { display: block; height: 180px; overflow: hidden; }
    .name { font-weight: 500; color: inherit; text-decoration: none; display: block; margin-top: 8px; }
    .cat { color: var(--mat-sys-outline); font-size: 12px; }
    .price { margin: 6px 0; font-weight: 500; }
    .old { color: var(--mat-sys-outline); margin-left: 8px; font-weight: 400; }
    .sale { margin-left: 8px; background: #d1e7dd; color: #0f5132; border-radius: 10px; padding: 1px 8px; font-size: 12px; }
    mat-card-actions { margin-top: auto; padding: 8px 16px 16px; }
  `,
})
export class ProductCard {
  readonly product = input.required<ProductDto>();
  private readonly cart = inject(CartService);
  private readonly snack = inject(MatSnackBar);

  add(): void {
    this.cart.add(this.product(), 1);
    this.snack.open(`${this.product().name} added to cart`, undefined, { duration: 1500 });
  }
}
