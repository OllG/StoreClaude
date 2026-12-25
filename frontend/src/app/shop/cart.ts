import { CurrencyPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { CartSyncService } from '../core/cart-sync.service';
import { CartService } from '../core/cart.service';
import { ProductImage } from '../shared/product-image';

@Component({
  selector: 'app-cart',
  imports: [CurrencyPipe, FormsModule, MatButtonModule, MatIconModule, RouterLink, ProductImage],
  template: `
    <h1>Your cart</h1>
    @if (cart.loading()) {
      <p>Loading your cart…</p>
    } @else if (cart.items().length === 0) {
      <p data-testid="cart-empty">Your cart is empty. <a routerLink="/products">Browse products</a></p>
    } @else {
      <table class="tbl" data-testid="cart-table">
        @for (i of cart.items(); track i.productId) {
          <tr [attr.data-testid]="'cart-item-' + i.productId">
            <td class="thumb"><app-product-image [src]="i.imageUrl" [alt]="i.name" /></td>
            <td><a [routerLink]="['/products', i.productId]" data-testid="cart-item-name">{{ i.name }}</a></td>
            <td data-testid="cart-item-price">{{ i.unitPrice | currency: 'PLN' }}</td>
            <td>
              <input type="number" min="1" [max]="i.maxStock" class="q" [ngModel]="i.quantity"
                (ngModelChange)="cart.setQuantity(i.productId, $event)"
                (blur)="restore($event, i.quantity)" data-testid="cart-item-quantity" />
              <small>max {{ i.maxStock }}</small>
            </td>
            <td data-testid="cart-item-total">{{ i.unitPrice * i.quantity | currency: 'PLN' }}</td>
            <td><button mat-icon-button (click)="cart.remove(i.productId)" aria-label="Remove" data-testid="cart-item-remove"><mat-icon>delete</mat-icon></button></td>
          </tr>
        }
      </table>
      <p class="total">Total: <b data-testid="cart-total">{{ cart.total() | currency: 'PLN' }}</b></p>
      <a mat-flat-button routerLink="/checkout" data-testid="go-to-checkout">Checkout</a>
      <button mat-button (click)="cart.clear()" data-testid="cart-clear">Clear cart</button>
    }
  `,
  styles: `
    .tbl { border-collapse: collapse; width: 100%; max-width: 75rem; }
    .tbl td { padding: 0.5rem; border-bottom: 1px solid var(--mat-sys-outline-variant); vertical-align: middle; }
    .thumb { width: 4rem; height: 4rem; }
    .thumb app-product-image { height: 4rem; }
    .q { font-size: 0.83333rem; width: 4rem; }
    .total { font-size: 1.125rem; }
    @media (max-width: 600px) {
      .tbl, .tbl tbody { display: block; }
      .tbl tr { display: grid; grid-template-columns: 72px minmax(0, 1fr) auto; gap: 4px 12px; align-items: center; padding: 12px 0; border-bottom: 1px solid var(--mat-sys-outline-variant); }
      .tbl td { padding: 0; border: 0; }
      .tbl td:nth-child(1) { grid-area: 1 / 1 / 4 / 2; width: 72px; align-self: start; }
      .tbl td:nth-child(2) { grid-area: 1 / 2; } .tbl td:nth-child(6) { grid-area: 1 / 3; justify-self: end; }
      .tbl td:nth-child(3) { grid-area: 2 / 2; color: var(--mat-sys-on-surface-variant); }
      .tbl td:nth-child(4) { grid-area: 3 / 2; } .tbl td:nth-child(5) { grid-area: 3 / 3; font-weight: 500; }
      .q { box-sizing: border-box; height: 40px; margin-right: 8px; font-size: 16px; }
    }
  `,
})
export class CartPage {
  protected readonly cart = inject(CartService);

  constructor() {
    inject(CartSyncService).refresh();
  }

  /** A field left empty shows the quantity that is still in the cart. */
  protected restore(e: Event, quantity: number): void {
    const input = e.target as HTMLInputElement;
    if (input.value === '') input.value = String(quantity);
  }
}
