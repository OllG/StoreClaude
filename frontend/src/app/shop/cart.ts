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
    @if (cart.items().length === 0) {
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
    .tbl { border-collapse: collapse; width: 100%; }
    .tbl td { padding: 8px; border-bottom: 1px solid var(--mat-sys-outline-variant); vertical-align: middle; }
    .thumb { width: 64px; height: 64px; }
    .thumb app-product-image { height: 64px; }
    .q { width: 64px; }
    .total { font-size: 18px; }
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
