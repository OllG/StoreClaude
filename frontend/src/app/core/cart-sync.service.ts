import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { catchError, forkJoin, map, of } from 'rxjs';
import { CartService } from './cart.service';
import { ProductDto } from './models';
import { ShopApi } from './shop-api.service';

/** Refreshes the prices and stock stored with the cart, which may be stale in localStorage. */
@Injectable({ providedIn: 'root' })
export class CartSyncService {
  private readonly api = inject(ShopApi);
  private readonly cart = inject(CartService);
  private readonly snack = inject(MatSnackBar);

  refresh(): void {
    const requests = this.cart.items().map(({ productId }) =>
      this.api.product(productId, true).pipe(
        map((p): [number, ProductDto | null | undefined] => [productId, p]),
        // Only a 404 removes the row; on any other error it stays as it is.
        catchError((e: HttpErrorResponse) =>
          of<[number, ProductDto | null | undefined]>([productId, e.status === 404 ? null : undefined]),
        ),
      ),
    );
    // forkJoin of an empty array completes without emitting.
    forkJoin(requests).subscribe((results) => {
      const fresh = new Map<number, ProductDto | null>();
      for (const [id, p] of results) if (p !== undefined) fresh.set(id, p);
      const removed = this.cart.sync(fresh);
      if (removed.length) {
        this.snack.open(`Removed from your cart, no longer available: ${removed.join(', ')}`, 'OK', { duration: 6000 });
      }
    });
  }
}
